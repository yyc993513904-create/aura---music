# Bundled Demo Music Licenses (`assets/demo_music/`)

Place 4–6 explicitly licensed (original, artist-authorized, or CC0 / royalty-free redistributable) AAC/M4A tracks and square JPG covers in this directory, register them in `manifest.json`, and document each track's exact license and attribution below before publishing a release build.

## Manifest Schema (`manifest.json`)
```json
{
  "version": 1,
  "tracks": [
    {
      "id": "demo_01",
      "title": "Track Title",
      "artist": "Artist Name",
      "album": "Aura Spatial Demo",
      "durationMs": 210000,
      "file": "track_01.m4a",
      "cover": "cover_01.jpg",
      "license": "CC0 1.0 Universal"
    }
  ]
}
```

## Track Attribution Log
_(Add each bundled track's title, author, source URL, and license terms here.)_
