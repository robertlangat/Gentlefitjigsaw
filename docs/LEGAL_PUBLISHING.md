# Publishing the Terms of Use and Privacy Policy

The drafts live in `app/src/main/assets/legal/terms.md` and `privacy.md`. The app shows them under **Settings → About**. Google Play also needs the privacy policy at a public URL.

> These are drafts written from the app's real behaviour. They are not legal advice. Have them reviewed for the countries you publish in.

## 1. Fill in the placeholders

Search both files for `[` and replace the placeholders:

- `[Publisher name]` and `[contact email]`
- `[your website]`, for example `https://gentlefitjigsaw.com`
- `[catalog host]`, `[hosting provider]` and the log retention `[number]` of days

If you later add analytics, crash reporting, accounts, ads or purchases, the privacy policy and the Play **Data safety** form must be updated **before** that release.

## 2. Build the web pages

```bash
python3 tools/build_legal_site.py site
```

This writes `site/index.html`, `site/terms/index.html` and `site/privacy/index.html`. They are plain, self-contained pages with no trackers.

## 3. Host them under your own domain

Any static host works. Two common options:

**GitHub Pages and your domain**

1. Create a repository such as `gentlefit-site` and copy the contents of `site/` into it.
2. Go to Settings → Pages → Deploy from branch → `main` / root.
3. Under Custom domain, enter `gentlefitjigsaw.com` (or `legal.yourdomain.com`), then tick **Enforce HTTPS**.
4. At your DNS provider, add a `CNAME` record pointing `www` (or the subdomain) at `<your-user>.github.io`. For an apex domain, add GitHub's `A` records.

**Netlify / Cloudflare Pages:** drag the `site/` folder into a new site, then add your domain under *Domain settings*. Both handle HTTPS automatically.

The pages will then be at `https://yourdomain/terms/` and `https://yourdomain/privacy/`.

## 4. Link them

- In Play Console, go to App content → Privacy policy and enter `https://yourdomain/privacy/`.
- Fill in the **Data safety** form so it matches the policy: no user data is collected or shared, the catalog and pictures are fetched over HTTPS (encrypted in transit), and there's no account deletion because there are no accounts.
- Keep the in-app copy and the website in sync. After editing the Markdown, rebuild the site and ship an app update.
