# Security

Report vulnerabilities through the repository's private vulnerability reporting feature once the owner enables it. Include the app version, Android version and reproduction details. Keep personal audio, filenames, content URIs and credentials out of public issues.

Gimmy uses scoped storage and read-only document grants. The optimized-copy provider is private, and external media controllers need Android trust or a Media3 notification connection. The service accepts new audio sources only from the app process's UID. Release signing secrets belong in the release environment.
