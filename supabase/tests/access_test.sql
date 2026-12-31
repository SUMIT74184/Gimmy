-- Checks sync and that accounts cannot reach each other's rows. Everything is rolled back at the end.
-- Run with: psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f supabase/tests/access_test.sql
begin;

insert into auth.users (id, email, raw_user_meta_data) values
    ('00000000-0000-4000-8000-00000000000a', 'a@example.test', '{"name": " Asha "}'),
    ('00000000-0000-4000-8000-00000000000b', 'b@example.test', '{"full_name": "Google Listener"}');

create function pg_temp.sign_in(account text) returns void language sql as $$
    select set_config('request.jwt.claims', json_build_object('sub', account, 'role', 'authenticated')::text, true);
$$;
create function pg_temp.fails(statement text) returns boolean language plpgsql as $$
begin
    execute statement;
    return false;
exception when insufficient_privilege or foreign_key_violation or unique_violation then
    return true;
end;
$$;

set local role authenticated;
select pg_temp.sign_in('00000000-0000-4000-8000-00000000000a');

do $$
declare
    phone uuid := '00000000-0000-4000-8000-0000000000d1';
    tablet uuid := '00000000-0000-4000-8000-0000000000d2';
    gym uuid := '00000000-0000-4000-8000-0000000000e1';
    changes jsonb;
    state jsonb;
begin
    changes := jsonb_build_object('device', jsonb_build_object('id', phone, 'name', 'Phone'),
        'songs', '[{"key": "s1", "title": "One", "artist": "Artist", "album": "Album", "genre": "", "duration_ms": 1000, "size_bytes": 5},
                   {"key": "s2", "title": "Two", "artist": "", "album": "Loose", "genre": "", "duration_ms": 0, "size_bytes": 0}]'::jsonb,
        'favorites_added', '["s1", "s2"]'::jsonb,
        'playlists_added', jsonb_build_array(jsonb_build_object('id', gym, 'name', 'Gym')),
        'playlist_songs_added', jsonb_build_array(
            jsonb_build_object('playlist', gym, 'key', 's1', 'added_at', 1700000000123),
            jsonb_build_object('playlist', gen_random_uuid(), 'key', 's1', 'added_at', 1)),
        'plays', '[{"key": "s1", "plays": 3, "last_played_at": 1700000000500}]'::jsonb);
    perform public.apply_library_changes(changes);
    perform public.apply_library_changes(changes);
    state := public.library_state(tablet);
    assert state ->> 'name' = 'Asha' and state ->> 'email' = 'a@example.test', state::text;
    assert jsonb_array_length(state -> 'favorites') = 2, state::text;
    assert state #>> '{playlists,0,songs,0,added_at}' = '1700000000123', state::text;
    assert state #>> '{plays,0,plays}' = '3' and state #>> '{plays,0,last_played_at}' = '1700000000500', state::text;
    assert jsonb_array_length(public.library_state(phone) -> 'plays') = 0, 'Own plays are kept apart';
    assert public.library_state(phone) #>> '{own_plays,0,plays}' = '3', 'A device can check what it reported';
    assert (select count(*) from public.albums) = 2 and (select count(*) from public.artists) = 1, 'Repeats must not duplicate';

    perform public.apply_library_changes(jsonb_build_object('device', jsonb_build_object('id', tablet),
        'favorites_removed', '["s2"]'::jsonb, 'plays', '[{"key": "s1", "plays": 2, "last_played_at": 1700000000900}]'::jsonb));
    assert public.library_state(phone) #>> '{plays,0,plays}' = '2', 'Phone sees the tablet''s plays';
    assert public.library_state(gen_random_uuid()) #>> '{plays,0,plays}' = '5', 'A new device sees every play';
    assert public.apply_library_changes(jsonb_build_object('device', jsonb_build_object('id', tablet),
        'clear_history', true)) is not null, 'Clearing returns its time';
    assert (select count(*) from public.listening_history) = 0, 'History is cleared on every device';
end;
$$;

select pg_temp.sign_in('00000000-0000-4000-8000-00000000000b');
do $$
declare
    other uuid := '00000000-0000-4000-8000-00000000000a';
    gym uuid := '00000000-0000-4000-8000-0000000000e1';
    changed integer;
begin
    assert public.library_state(gen_random_uuid()) ->> 'name' = 'Google Listener', 'Google names are used';
    assert (select count(*) from public.users) = 1, 'Only the own account is visible';
    assert (select count(*) from public.songs) + (select count(*) from public.playlists)
        + (select count(*) from public.favorites) + (select count(*) from public.playlist_songs)
        + (select count(*) from public.devices) + (select count(*) from public.artists)
        + (select count(*) from public.albums) + (select count(*) from public.listening_history) = 0,
        'Another account''s rows are hidden';
    update public.playlists set name = 'Taken' where id = gym;
    get diagnostics changed = row_count;
    assert changed = 0, 'Another account''s playlist cannot be renamed';
    delete from public.playlists where id = gym;
    get diagnostics changed = row_count;
    assert changed = 0, 'Another account''s playlist cannot be deleted';
    assert pg_temp.fails(format('insert into public.playlists (user_id, name) values (%L, %L)', other, 'Planted'));
    assert pg_temp.fails(format('insert into public.playlist_songs (playlist_id, song_id, user_id) values (%L, %L, %L)',
        gym, gen_random_uuid(), '00000000-0000-4000-8000-00000000000b')), 'Rows cannot point at another account';
    assert pg_temp.fails('update public.users set email = ''a@example.test'''), 'E-mail changes go through sign-in';
    assert pg_temp.fails('update public.users set id = gen_random_uuid()');
    -- Reusing another account's playlist id saves nothing and reveals nothing.
    perform public.apply_library_changes(jsonb_build_object('device', jsonb_build_object('id', gen_random_uuid()),
        'songs', '[{"key": "s1", "title": "Mine", "artist": "", "album": "", "genre": "", "duration_ms": 0, "size_bytes": 0}]'::jsonb,
        'playlists_added', jsonb_build_array(jsonb_build_object('id', gym, 'name', 'Mine')),
        'playlist_songs_added', jsonb_build_array(jsonb_build_object('playlist', gym, 'key', 's1', 'added_at', 1))));
    assert (select count(*) from public.playlist_songs) = 0;
    perform public.delete_account();
end;
$$;

select set_config('request.jwt.claims', '', true);
do $$
begin
    assert pg_temp.fails('select public.delete_account()'), 'Deleting needs a signed-in account';
    assert public.library_state(gen_random_uuid()) is null, 'No account, no library';
end;
$$;
set local role anon;
do $$
declare
    name text;
begin
    foreach name in array array['users', 'artists', 'albums', 'songs', 'playlists', 'playlist_songs', 'favorites',
            'devices', 'listening_history'] loop
        assert pg_temp.fails(format('select * from public.%I', name)), name || ' must be closed to visitors';
    end loop;
    assert pg_temp.fails('select public.library_state(gen_random_uuid())');
    assert pg_temp.fails('select public.apply_library_changes(''{}'')');
    assert pg_temp.fails('select public.delete_account()');
end;
$$;

reset role;
do $$
declare
    account uuid := (select id from auth.users where email = 'a@example.test');
    owner_column text;
    table_name text;
    remaining bigint;
begin
    assert (select count(*) from auth.users where email = 'b@example.test') = 0, 'The deleted account is gone';
    assert (select name from public.playlists where id = '00000000-0000-4000-8000-0000000000e1') = 'Gym', 'The other account is untouched';
    delete from auth.users where email = 'a@example.test';
    foreach table_name in array array['users', 'artists', 'albums', 'songs', 'playlists', 'playlist_songs', 'favorites',
            'devices', 'listening_history'] loop
        owner_column := case table_name when 'users' then 'id' else 'user_id' end;
        execute format('select count(*) from public.%I where %I = $1', table_name, owner_column) into remaining using account;
        assert remaining = 0, 'Deleting an account must empty its ' || table_name;
    end loop;
end;
$$;
rollback;
\echo 'Access tests passed'
