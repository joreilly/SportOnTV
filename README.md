# SportOnTV

Compose Multiplatform app (Android, iOS, Desktop) showing the live sport on TV in Ireland and the
UK: football, rugby, basketball, golf, tennis and motorsport, with the channels showing it.

## Where the listings come from

`proxy/` is a Cloudflare Worker that reads Sky's TV guide for each region's channels
(`proxy/src/epg.js`), keeps the live events in the app's sports, merges simulcasts into one entry,
and caches the result for 30 minutes so every user shares one set of requests to Sky. The app calls
its `/epg?d=YYYY-MM-DD&r=ie|uk` route:

- Ireland (`ie`): the Irish feeds of Sky Sports, TNT Sports and Premier Sports, plus RTÉ, Virgin
  Media, TG4, BBC NI, UTV, ITV4, Channel 4 and 5.
- UK (`uk`): the UK feeds of Sky Sports, TNT Sports and Premier Sports, plus BBC One and Two, ITV1,
  ITV4, Channel 4 and 5.

Sky's guide endpoint is what sky.com's own TV guide uses, not a documented API, so it may change or
disappear, and the app has no other source. Because the parsing lives in the Worker, a fix there
reaches every user without an app update. Check Sky's terms before relying on it in a published
app.

The app uses the deployed Worker at `https://sportontv.joreilly.workers.dev` by default. To use
another deployment, or `npx wrangler dev` while working on the Worker, set it in
`local.properties`:

```
proxy_url=https://sportontv.<subdomain>.workers.dev
```

## Deploying the proxy

Needs a free Cloudflare account:

```
cd proxy
npm install
npx wrangler login
npx wrangler deploy    # prints https://sportontv.<subdomain>.workers.dev
```

After changing what the Worker returns, bump `CACHE_VERSION` in `proxy/src/index.js` so the change
shows at once rather than when cached responses expire. To check caching on the deployed Worker,
request the same URL twice with `curl -I` and look for `x-cache: HIT` on the second.

The sports the app offers come from the Worker too: `SPORTS` in `proxy/src/epg.js` lists each one's
label, emoji, Sky genre codes and whether it's selected by default. To add a sport, add an entry
there and deploy (bumping `CACHE_VERSION`); the app shows it on its next load, with no app update.

## Running

- Android: `./gradlew :androidApp:installDebug`
- Desktop: `./gradlew :composeApp:run`
- iOS: open `iosApp/iosApp.xcodeproj` in Xcode

## Tests

- JVM: `./gradlew :composeApp:jvmTest`
- iOS simulator: `./gradlew :composeApp:iosSimulatorArm64Test`
- Proxy: `cd proxy && npm test`
