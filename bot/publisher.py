#!/usr/bin/env python3
"""Publish the same three RSS feeds used by the NEXUS NEWS Android app."""
import os, json, re, html, time
from pathlib import Path
from urllib.parse import urljoin
import requests
import feedparser

FEEDS = [
    ("BBC فارسی", "https://feeds.bbci.co.uk/persian/rss.xml"),
    ("صدای آمریکا", "https://ir.voanews.com/api/zbtpil-vomx-tpeqiyp"),
    ("ایران اینترنشنال", "https://www.iranintl.com/feed"),
]
API = "https://api.telegram.org/bot" + os.environ["BOT_TOKEN"]
CHAT_ID = os.environ["TELEGRAM_CHAT_ID"]
GH_TOKEN = os.environ["GITHUB_TOKEN"]
GH_REPO = os.environ["GITHUB_REPOSITORY"]
STATE_PATH = "bot/published.json"
HEADERS = {"User-Agent": "NexusNews/1.0 (RSS publisher)"}
session = requests.Session()
session.headers.update(HEADERS)

def plain(value):
    value = re.sub(r"<[^>]+>", " ", value or "")
    return re.sub(r"\s+", " ", html.unescape(value)).strip()

def image_for(entry):
    for item in entry.get("media_content", []) + entry.get("media_thumbnail", []):
        if item.get("url"): return item["url"]
    for item in entry.get("links", []):
        if item.get("rel") == "enclosure" and item.get("type", "").startswith("image/"):
            return item.get("href")
    raw = entry.get("summary", "")
    match = re.search(r"<img[^>]+src=([^ >]+)", raw, re.I)
    return urljoin(entry.get("link", ""), match.group(1).strip(chr(34) + chr(39))) if match else None

def load_state():
    url = f"https://api.github.com/repos/{GH_REPO}/contents/{STATE_PATH}"
    r = requests.get(url, headers={"Authorization": f"Bearer {GH_TOKEN}", "Accept": "application/vnd.github+json"})
    if r.status_code == 404: return set(), None
    r.raise_for_status()
    import base64
    data = r.json()
    return set(json.loads(base64.b64decode(data["content"] or "").decode() or "[]")), data["sha"]

def save_state(ids, sha):
    import base64
    url = f"https://api.github.com/repos/{GH_REPO}/contents/{STATE_PATH}"
    payload = {"message": "Update Telegram publisher deduplication state",
               "content": base64.b64encode(json.dumps(sorted(ids)[-5000:], ensure_ascii=False, indent=2).encode()).decode(),
               "branch": "main"}
    if sha: payload["sha"] = sha
    r = requests.put(url, headers={"Authorization": f"Bearer {GH_TOKEN}", "Accept": "application/vnd.github+json"}, json=payload)
    r.raise_for_status()

def send(item):
    caption = f"<b>{html.escape(item['source'])}</b>\n\n<b>{html.escape(item['title'])}</b>"
    if item["description"]: caption += "\n\n" + html.escape(item["description"][:650])
    caption += f"\n\n<a href=\"{html.escape(item['link'], quote=True)}\">مشاهده خبر در منبع اصلی</a>"
    if item["image"]:
        r = requests.post(API + "/sendPhoto", data={"chat_id": CHAT_ID, "photo": item["image"], "caption": caption[:1024], "parse_mode": "HTML"}, timeout=35)
        if r.ok: return
        print("Photo failed; sending text:", r.text[:300])
    r = requests.post(API + "/sendMessage", data={"chat_id": CHAT_ID, "text": caption[:4000], "parse_mode": "HTML", "disable_web_page_preview": False}, timeout=35)
    r.raise_for_status()

def main():
    published, state_sha = load_state()
    fresh = []
    for source, url in FEEDS:
        feed = feedparser.parse(url)
        if feed.bozo and not feed.entries: print("Feed warning:", source, feed.bozo_exception)
        for e in feed.entries:
            link = e.get("link", "").strip()
            title = plain(e.get("title", ""))
            if not link.startswith("http") or not title: continue
            uid = e.get("id") or link
            if uid in published: continue
            desc = plain(e.get("summary", ""))[:700]
            fresh.append({"id": uid, "source": source, "title": title, "description": desc,
                          "link": link, "image": image_for(e),
                          "date": e.get("published_parsed") or e.get("updated_parsed")})
    fresh.sort(key=lambda x: time.mktime(x["date"]) if x["date"] else 0)
    # First launch is intentionally limited to the newest 15 items to avoid flooding a group.
    for item in fresh[-15:]:
        send(item)
        published.add(item["id"])
        time.sleep(1.2)
        print("Published:", item["source"], item["title"])
    save_state(published, state_sha)
    print("New posts:", min(len(fresh), 15))

if __name__ == "__main__":
    main()
