import os, json, time, hashlib, html
import requests
import feedparser

TOKEN = os.environ["TELEGRAM_BOT_TOKEN"]
CHAT_ID = os.environ["TELEGRAM_CHAT_ID"]
GH_TOKEN = os.environ["GITHUB_TOKEN"]
GH_REPO = os.environ["GITHUB_REPOSITORY"]
STATE_PATH = "telegram-bot/state.json"
API = f"https://api.github.com/repos/{GH_REPO}/contents/{STATE_PATH}"
TG = f"https://api.telegram.org/bot{TOKEN}"

FEEDS = [
    ("BBC فارسی", "https://feeds.bbci.co.uk/persian/rss.xml"),
    ("صدای آمریکا", "https://ir.voanews.com/api/zbtpil-vomx-tpeqiyp"),
    ("ایران اینترنشنال", "https://www.iranintl.com/feed"),
]

session = requests.Session()
session.headers.update({"User-Agent": "NexusNewsTelegramBot/1.0"})

def telegram(method, payload, photo_url=None):
    endpoint = TG + ("/sendPhoto" if photo_url else "/" + method)
    data = dict(payload)
    if photo_url:
        data["photo"] = photo_url
    response = session.post(endpoint, data=data, timeout=30)
    response.raise_for_status()
    result = response.json()
    if not result.get("ok"):
        raise RuntimeError(f"Telegram API error: {result}")
    return result

def load_state():
    r = session.get(API, headers={"Authorization": f"Bearer {GH_TOKEN}", "Accept": "application/vnd.github+json"}, timeout=20)
    if r.status_code == 404:
        return set(), None
    r.raise_for_status()
    obj = r.json()
    import base64
    raw = base64.b64decode(obj["content"]).decode("utf-8")
    return set(json.loads(raw).get("posted", [])), obj["sha"]

def save_state(posted, sha):
    import base64
    raw = json.dumps({"posted": sorted(posted)[-3000:]}, ensure_ascii=False, indent=2)
    payload = {"message": "Update Telegram news bot posting state", "content": base64.b64encode(raw.encode()).decode()}
    if sha:
        payload["sha"] = sha
    r = session.put(API, headers={"Authorization": f"Bearer {GH_TOKEN}", "Accept": "application/vnd.github+json"}, json=payload, timeout=20)
    r.raise_for_status()

def entry_image(entry):
    for item in entry.get("media_content", []) + entry.get("media_thumbnail", []):
        if item.get("url"):
            return item["url"]
    for link in entry.get("links", []):
        if link.get("rel") == "enclosure" and link.get("type", "").startswith("image/"):
            return link.get("href")
    return None

def main():
    posted, state_sha = load_state()
    fresh = []
    for source, url in FEEDS:
        feed = feedparser.parse(url)
        if feed.bozo and not feed.entries:
            print(f"Feed unavailable: {source}: {feed.bozo_exception}")
            continue
        for item in feed.entries[:20]:
            link = item.get("link", "").strip()
            title = item.get("title", "").strip()
            if not link or not title:
                continue
            key = hashlib.sha256(link.encode()).hexdigest()
            if key in posted:
                continue
            summary = item.get("summary", "") or item.get("description", "")
            summary = html.unescape(__import__("re").sub("<[^>]+>", " ", summary))
            summary = " ".join(summary.split())[:650]
            fresh.append((item.get("published_parsed") or time.gmtime(0), source, title, summary, link, entry_image(item), key))
    fresh.sort(key=lambda x: x[0])
    new_keys = []
    for _, source, title, summary, link, photo, key in fresh[-12:]:
        caption = f"<b>{html.escape(title)}</b>\n\n"
        if summary:
            caption += f"{html.escape(summary)}\n\n"
        caption += f"📰 {html.escape(source)}\n<a href=\"{html.escape(link, quote=True)}\">متن کامل خبر</a>\n\n@nexusnews"
        try:
            if photo:
                try:
                    telegram("sendMessage", {"chat_id": CHAT_ID, "text": caption, "parse_mode": "HTML", "disable_web_page_preview": "false"})
                except Exception:
                    telegram("sendMessage", {"chat_id": CHAT_ID, "text": caption, "parse_mode": "HTML"})
            else:
                telegram("sendMessage", {"chat_id": CHAT_ID, "text": caption, "parse_mode": "HTML", "disable_web_page_preview": "false"})
            posted.add(key)
            new_keys.append(key)
            time.sleep(1.2)
        except Exception as exc:
            print(f"Telegram post failed for {link}: {exc}")
            raise
    if new_keys:
        save_state(posted, state_sha)
    print(f"Published {len(new_keys)} news items.")

if __name__ == "__main__":
    main()
