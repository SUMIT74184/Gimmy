-- Gimmy accounts and library sync.
-- Every row belongs to one account. Row level security below lets people reach only their own rows,
-- which is what makes it safe to ship the project's publishable key inside the app.
-- Passwords are not stored here: Supabase Auth keeps them, hashed, in its own auth.users table.

create table public.users (
    id uuid primary key references auth.users (id) on delete cascade,
    email text,
    name text not null default '' check (char_length(name) <= 40),
    history_cleared_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table public.artists (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null default auth.uid() references public.users (id) on delete cascade,
    name text not null check (char_length(name) between 1 and 300),
    unique (user_id, name),
    unique (id, user_id)
);

create table public.albums (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null default auth.uid() references public.users (id) on delete cascade,
    artist_id uuid,
    title text not null check (char_length(title) between 1 and 300),
    unique nulls not distinct (user_id, title, artist_id),
    unique (id, user_id),
    foreign key (artist_id, user_id) references public.artists (id, user_id)
);

-- song_key identifies the same song on different phones. The app derives it from title, artist and length.
-- storage_path is reserved for a file in Supabase Storage. The app does not upload music.
create table public.songs (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null default auth.uid() references public.users (id) on delete cascade,
    artist_id uuid,
    album_id uuid,
    song_key text not null check (char_length(song_key) between 1 and 100),
    title text not null check (char_length(title) <= 300),
    genre text not null default '' check (char_length(genre) <= 300),
    duration_ms bigint not null default 0 check (duration_ms >= 0),
    size_bytes bigint not null default 0 check (size_bytes >= 0),
    storage_path text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique (user_id, song_key),
    unique (id, user_id),
    foreign key (artist_id, user_id) references public.artists (id, user_id),
    foreign key (album_id, user_id) references public.albums (id, user_id)
);

create table public.playlists (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null default auth.uid() references public.users (id) on delete cascade,
    name text not null check (char_length(name) <= 300),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique (id, user_id)
);

-- The two-column references below stop a row from pointing at another account's playlist, song or device.
create table public.playlist_songs (
    playlist_id uuid not null,
    song_id uuid not null,
    user_id uuid not null default auth.uid() references public.users (id) on delete cascade,
    added_at timestamptz not null default now(),
    primary key (playlist_id, song_id),
    foreign key (playlist_id, user_id) references public.playlists (id, user_id) on delete cascade,
    foreign key (song_id, user_id) references public.songs (id, user_id) on delete cascade
);

create table public.favorites (
    user_id uuid not null default auth.uid() references public.users (id) on delete cascade,
    song_id uuid not null,
    created_at timestamptz not null default now(),
    primary key (user_id, song_id),
    foreign key (song_id, user_id) references public.songs (id, user_id) on delete cascade
);

create table public.devices (
    user_id uuid not null default auth.uid() references public.users (id) on delete cascade,
    id uuid not null,
    name text not null default '' check (char_length(name) <= 100),
    platform text not null default '' check (char_length(platform) <= 50),
    app_version text not null default '' check (char_length(app_version) <= 50),
    created_at timestamptz not null default now(),
    last_synced_at timestamptz not null default now(),
    primary key (user_id, id)
);

-- One row for each song on each device. Devices only write their own counts, so adding them up never
-- counts a play twice and phones that were offline cannot overwrite each other.
create table public.listening_history (
    user_id uuid not null default auth.uid() references public.users (id) on delete cascade,
    device_id uuid not null,
    song_id uuid not null,
    plays integer not null check (plays >= 0),
    last_played_at timestamptz not null,
    primary key (user_id, device_id, song_id),
    foreign key (user_id, device_id) references public.devices (user_id, id) on delete cascade,
    foreign key (song_id, user_id) references public.songs (id, user_id) on delete cascade
);

create index albums_artist on public.albums (artist_id, user_id);
create index songs_artist on public.songs (artist_id, user_id);
create index songs_album on public.songs (album_id, user_id);
create index playlists_user on public.playlists (user_id);
create index playlist_songs_song on public.playlist_songs (song_id, user_id);
create index playlist_songs_user on public.playlist_songs (user_id);
create index favorites_song on public.favorites (song_id, user_id);
create index listening_history_song on public.listening_history (song_id, user_id);

-- Access: nothing for visitors, own rows only for people who are signed in.

do $$
declare
    name text;
begin
    foreach name in array array['users', 'artists', 'albums', 'songs', 'playlists', 'playlist_songs',
            'favorites', 'devices', 'listening_history'] loop
        execute format('alter table public.%I enable row level security', name);
        execute format('revoke all on public.%I from anon, authenticated', name);
        execute format('grant select on public.%I to authenticated', name);
        if name <> 'users' then
            execute format('grant insert, update, delete on public.%I to authenticated', name);
            execute format('create policy "Own rows" on public.%I for all to authenticated '
                    'using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()))', name);
        end if;
    end loop;
end;
$$;

create policy "Read own account" on public.users for select to authenticated using (id = (select auth.uid()));
create policy "Update own account" on public.users for update to authenticated
    using (id = (select auth.uid())) with check (id = (select auth.uid()));
grant update (name, history_cleared_at, updated_at) on public.users to authenticated;

-- An account row appears with every sign-up, including Google, and follows email changes.

create function public.save_account() returns trigger language plpgsql security definer set search_path = '' as $$
begin
    insert into public.users (id, email, name)
    values (new.id, new.email, left(trim(coalesce(new.raw_user_meta_data ->> 'name',
            new.raw_user_meta_data ->> 'full_name', '')), 40))
    on conflict (id) do update set email = excluded.email, updated_at = now();
    return new;
end;
$$;
revoke execute on function public.save_account() from public, anon, authenticated;

create trigger gimmy_account_created after insert on auth.users
    for each row execute function public.save_account();
create trigger gimmy_account_email_changed after update of email on auth.users
    for each row when (old.email is distinct from new.email) execute function public.save_account();

insert into public.users (id, email, name)
select id, email, left(trim(coalesce(raw_user_meta_data ->> 'name', raw_user_meta_data ->> 'full_name', '')), 40)
from auth.users on conflict (id) do nothing;

-- Everything a device needs to compare with its own library. Plays are the total from the other devices, and own_plays
-- is what the device itself reported before.

create function public.library_state(device uuid) returns jsonb
language sql stable security invoker set search_path = '' as $$
    select jsonb_build_object(
        'name', u.name,
        'email', u.email,
        'history_cleared_at', u.history_cleared_at,
        'favorites', (
            select coalesce(jsonb_agg(s.song_key), '[]') from public.favorites f
            join public.songs s on s.id = f.song_id where f.user_id = u.id),
        'playlists', (
            select coalesce(jsonb_agg(jsonb_build_object('id', p.id, 'name', p.name, 'songs', (
                select coalesce(jsonb_agg(jsonb_build_object('key', s.song_key,
                        'added_at', floor(extract(epoch from ps.added_at) * 1000)::bigint)), '[]')
                from public.playlist_songs ps join public.songs s on s.id = ps.song_id
                where ps.playlist_id = p.id))), '[]')
            from public.playlists p where p.user_id = u.id),
        'plays', (
            select coalesce(jsonb_agg(jsonb_build_object('key', other.song_key, 'plays', other.plays,
                    'last_played_at', floor(extract(epoch from other.last_played_at) * 1000)::bigint)), '[]')
            from (select s.song_key, sum(h.plays) as plays, max(h.last_played_at) as last_played_at
                from public.listening_history h join public.songs s on s.id = h.song_id
                where h.user_id = u.id and h.device_id <> device group by s.song_key) other),
        'own_plays', (
            select coalesce(jsonb_agg(jsonb_build_object('key', s.song_key, 'plays', h.plays)), '[]')
            from public.listening_history h join public.songs s on s.id = h.song_id
            where h.user_id = u.id and h.device_id = device))
    from public.users u where u.id = (select auth.uid());
$$;

-- Applies one device's changes together, or none of them. Repeating a call has no further effect,
-- so a phone that loses its connection can simply try again. Returns when history was last cleared.

create function public.apply_library_changes(changes jsonb) returns timestamptz
language plpgsql security invoker set search_path = '' as $$
declare
    account uuid := auth.uid();
    device uuid := (changes #>> '{device,id}')::uuid;
begin
    if account is null then
        raise exception 'Sign in to save library changes' using errcode = '42501';
    end if;

    insert into public.devices (user_id, id, name, platform, app_version)
    values (account, device, left(coalesce(changes #>> '{device,name}', ''), 100),
            left(coalesce(changes #>> '{device,platform}', ''), 50),
            left(coalesce(changes #>> '{device,app_version}', ''), 50))
    on conflict (user_id, id) do update set name = excluded.name, platform = excluded.platform,
        app_version = excluded.app_version, last_synced_at = now();

    if changes ? 'name' then
        update public.users set name = left(trim(changes ->> 'name'), 40), updated_at = now() where id = account;
    end if;

    if (changes ->> 'clear_history')::boolean then
        delete from public.listening_history where user_id = account;
        update public.users set history_cleared_at = clock_timestamp() where id = account;
    end if;

    create temporary table incoming on commit drop as
    select distinct on (key) key, left(trim(title), 300) as title, left(trim(artist), 300) as artist,
        left(trim(album), 300) as album, left(trim(genre), 300) as genre,
        greatest(duration_ms, 0) as duration_ms, greatest(size_bytes, 0) as size_bytes
    from jsonb_to_recordset(coalesce(changes -> 'songs', '[]')) as song (key text, title text, artist text,
        album text, genre text, duration_ms bigint, size_bytes bigint);

    insert into public.artists (user_id, name)
    select distinct account, artist from pg_temp.incoming where artist <> '' on conflict do nothing;

    insert into public.albums (user_id, artist_id, title)
    select distinct account, a.id, i.album from pg_temp.incoming i
    left join public.artists a on a.user_id = account and a.name = i.artist
    where i.album <> '' on conflict do nothing;

    insert into public.songs as saved (user_id, artist_id, album_id, song_key, title, genre, duration_ms, size_bytes)
    select account, a.id, b.id, i.key, i.title, coalesce(i.genre, ''), i.duration_ms, i.size_bytes
    from pg_temp.incoming i
    left join public.artists a on a.user_id = account and a.name = i.artist
    left join public.albums b on b.user_id = account and b.title = i.album and b.artist_id is not distinct from a.id
    on conflict (user_id, song_key) do update set artist_id = excluded.artist_id, album_id = excluded.album_id,
        title = excluded.title, genre = excluded.genre, duration_ms = excluded.duration_ms,
        size_bytes = excluded.size_bytes, updated_at = now()
    where (saved.title, saved.artist_id, saved.album_id) is distinct from
        (excluded.title, excluded.artist_id, excluded.album_id);

    delete from public.favorites f using public.songs s
    where f.user_id = account and s.id = f.song_id
        and s.song_key in (select jsonb_array_elements_text(coalesce(changes -> 'favorites_removed', '[]')));
    insert into public.favorites (user_id, song_id)
    select account, s.id from public.songs s where s.user_id = account
        and s.song_key in (select jsonb_array_elements_text(coalesce(changes -> 'favorites_added', '[]')))
    on conflict do nothing;

    delete from public.playlists p where p.user_id = account
        and p.id in (select jsonb_array_elements_text(coalesce(changes -> 'playlists_removed', '[]'))::uuid);
    insert into public.playlists (id, user_id, name)
    select p.id, account, left(p.name, 300)
    from jsonb_to_recordset(coalesce(changes -> 'playlists_added', '[]')) as p (id uuid, name text)
    on conflict (id) do nothing;

    -- A playlist deleted on another device in the meantime is skipped by these joins.
    delete from public.playlist_songs ps
    using jsonb_to_recordset(coalesce(changes -> 'playlist_songs_removed', '[]')) as r (playlist uuid, key text),
        public.songs s
    where ps.user_id = account and ps.playlist_id = r.playlist and ps.song_id = s.id and s.song_key = r.key;
    insert into public.playlist_songs (playlist_id, song_id, user_id, added_at)
    select p.id, s.id, account, to_timestamp(r.added_at / 1000.0)
    from jsonb_to_recordset(coalesce(changes -> 'playlist_songs_added', '[]'))
        as r (playlist uuid, key text, added_at bigint)
    join public.playlists p on p.id = r.playlist and p.user_id = account
    join public.songs s on s.song_key = r.key and s.user_id = account
    on conflict do nothing;

    insert into public.listening_history (user_id, device_id, song_id, plays, last_played_at)
    select account, device, s.id, r.plays, to_timestamp(r.last_played_at / 1000.0)
    from jsonb_to_recordset(coalesce(changes -> 'plays', '[]')) as r (key text, plays integer, last_played_at bigint)
    join public.songs s on s.song_key = r.key and s.user_id = account
    on conflict (user_id, device_id, song_id) do update set plays = excluded.plays,
        last_played_at = greatest(public.listening_history.last_played_at, excluded.last_played_at);

    drop table pg_temp.incoming;
    return (select history_cleared_at from public.users where id = account);
end;
$$;

-- Removes the sign-in and, through the references above, everything stored for it.

create function public.delete_account() returns void language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null then
        raise exception 'Sign in to delete your account' using errcode = '42501';
    end if;
    delete from auth.users where id = auth.uid();
end;
$$;

revoke execute on function public.library_state(uuid), public.apply_library_changes(jsonb), public.delete_account()
    from public, anon;
grant execute on function public.library_state(uuid), public.apply_library_changes(jsonb), public.delete_account()
    to authenticated;
