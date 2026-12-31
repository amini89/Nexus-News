# NEXUS NEWS Telegram Publisher

This publisher reads the exact same RSS endpoints as the Android app:
- BBC Persian
- VOA Persian
- Iran International

It posts each new item with its source, headline, description, original link and RSS-provided image (when available). Duplicate IDs are stored in `bot/published.json`.

## One-time setup
1. Create a Telegram bot with @BotFather and copy its token.
2. Add the bot to your Telegram group/channel. In a channel, make it an administrator with permission to post messages.
3. Add two GitHub Actions repository secrets under Settings → Secrets and variables → Actions:
   - `BOT_TOKEN`: token from BotFather
   - `TELEGRAM_CHAT_ID`: target chat ID (for a public channel, use `@channelusername`; for a private group/channel, use its numeric ID)
4. In Settings → Actions → General, allow GitHub Actions to create and approve pull requests / read and write repository contents (workflow has contents: write).
5. Run the workflow once from Actions → NEXUS NEWS Telegram Publisher → Run workflow.

The schedule checks every 10 minutes. First run posts at most the newest 15 items to prevent flooding. Images are taken from the RSS metadata; if a source provides no image or Telegram cannot fetch it, the post falls back to a text message with the source link.
