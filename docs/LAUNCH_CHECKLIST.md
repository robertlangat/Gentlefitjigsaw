# Launch checklist: inputs still needed

The app is fully playable offline today, using the built-in set and the sample catalog. These items need decisions or content from you before a public launch.

## Hosting
- [ ] **Catalog host:** an HTTPS static host for `index.json`, the pages, `daily.json` and the images. Expect roughly 2–4 TB of monthly egress at scale, so a CDN or object storage is recommended (see `CATALOG_FORMAT.md`).
- [ ] **Catalog URL** passed to release builds with `-PgentlefitCatalogUrl=…`
- [ ] **Domain** for the Terms and Privacy pages (see `LEGAL_PUBLISHING.md`)
- [ ] Optional: a support email address or page

## Content
- [ ] **Licensed images for the online catalog.** The 30,000+ target needs sourcing. Right now there are 32 built-in pictures and a 252-item *sample* catalog of on-device generated art. Track the source, licence and evidence for each image.
- [ ] **Daily schedule:** fill `daily.json` at least 4–6 weeks ahead. Without it, players see the labelled offline pick.
- [ ] **Mystery pictures** for the hosted catalog (`mysteryEligible: true`)
- [ ] **Bonus collections:** titles, prices and pictures (`collections` + `collectionId`). Check that prices feel fair. A 36-piece puzzle earns 10 coins and a 400-piece puzzle earns 80.
- [ ] Optionally swap the procedurally drawn starter pictures for licensed photographs. Keep at least one per category in the APK so first launch works offline.

## Policy & store
- [ ] Complete the placeholders in the Terms and Privacy drafts, and get a legal review
- [ ] Play Console: privacy policy URL, Data safety form, content rating questionnaire (expect "Everyone"), target audience (adults, not designed for children), ads declaration ("No ads")
- [ ] Store listing: an icon (an adaptive icon is included), feature graphic, phone and tablet screenshots, and a short and full description that don't promise "30,000+ puzzles" until the catalog has them
- [ ] Release signing key and Play App Signing (see `RELEASE_SIGNING.md`)
- [ ] Bump `versionCode` and `versionName` for each release

## Device QA still pending
See `VERIFICATION.md` for the list of on-device checks.
