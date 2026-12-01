# Google Play store listing

[English (US)](README.md) | [繁體中文（台灣）](README.zh-TW.md)

This folder holds everything published on the app's Google Play listing, in English (US) and Traditional Chinese (Taiwan). Closed testing, open testing, and production releases share one listing, so there are no per-track copies of any file here.

## Folder layout

```text
docs/store-listing/
  app-icon.png                    512 × 512 PNG with alpha
  feature-graphic.png             1024 × 500 PNG without alpha (English)
  feature-graphic.zh-TW.png       1024 × 500 PNG without alpha (Traditional Chinese)
  graphics-source/                generate.py and launcher-icon.svg for the graphics above
  description/en-US/              short-description.txt and full-description.txt
  description/zh-TW/
  release-notes/en-US/            VERSION_NAME.txt, one file per released version
  release-notes/zh-TW/
  screenshots/app/                raw emulator captures from capture.sh
  screenshots/store/STYLE-NAME/   finished Play Store panels
```

## Descriptions

`short-description.txt` and `full-description.txt` hold the listing text for each locale. When a change adds, removes, or alters a feature described there, update both locales in the same change. Keep the short description within 80 characters and the full description within 4,000.

## Release notes

Each release saves its Google Play "What's new" text as `release-notes/en-US/VERSION_NAME.txt` and `release-notes/zh-TW/VERSION_NAME.txt`, where `VERSION_NAME` is the release's version name, such as `1.0.0`. Each file stays within Play's 500-character limit and ends with a single newline. The same file serves every track the version is released to. Do not change the files of earlier versions; if a version is rebuilt before upload, update its own files.

## Graphics

`python3 -I docs/store-listing/graphics-source/generate.py` regenerates `app-icon.png`, `feature-graphic.png`, and `feature-graphic.zh-TW.png` from `launcher-icon.svg` and each locale's dark-theme capture in `screenshots/app/`.

## Screenshots

One shared set of screenshots serves every track. They are refreshed only after a release build and only when the maintainer confirms. See [screenshots/README.md](screenshots/README.md) for the capture workflow, and the "Release builds" section of [AGENTS.md](../../AGENTS.md) for the full release checklist.
