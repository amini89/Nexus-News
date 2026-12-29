# NEXUS NEWS

A Persian Android news reader that brings BBC Persian, VOA Persian and Iran International feeds into one glass-inspired interface.

## Features
- Combined RSS feed with source filters, search and five-minute foreground refresh.
- Story cards with publisher image, title, timestamp, excerpt and original article link.
- Full publisher page opens inside the app's article reader (the publisher remains the source of the full text).
- Official YouTube live pages for BBC Persian, VOA Farsi and Iran International.
- Saved stories, Persian RTL interface and dark glassmorphism styling.
- GitHub Actions builds a debug APK and publishes it as the `latest` GitHub Release asset.

## News feeds
- BBC Persian: https://feeds.bbci.co.uk/persian/rss.xml
- VOA Persian: https://ir.voanews.com/api/zbtpil-vomx-tpeqiyp (official RSS subscription endpoint)
- Iran International: https://www.iranintl.com/feed

## Live channels
- BBC Persian: https://www.youtube.com/@BBCNewsPersian/live
- VOA Farsi: https://www.youtube.com/@VOAFarsi/live
- Iran International: https://www.youtube.com/@IRANINTL/live

## Build locally
Open this project in Android Studio (JDK 17, Android SDK 35) or run:
```bash
gradle assembleDebug
```
APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Download
Open the repository's [Releases](https://github.com/amini89/Nexus-News/releases/latest) page and download `Nexus-News.apk`.

## Notes
This app is an independent feed reader and is not affiliated with the publishers. RSS availability and live-stream availability are controlled by each publisher. Article pages are loaded from their original publisher URLs; the app does not republish complete copyrighted articles.
