// Live sport on a region's TV channels, from Sky's TV guide. This isn't a documented public API:
// it's what sky.com's own TV guide uses (and what iptv-org/epg's sky.com grabber reads), so it
// could change without notice, and the app has no other source: a fix here reaches every user
// at once.

const SKY_SCHEDULE = "https://awk.epgsky.com/hawk/linear/schedule";

// Sky service IDs per region, from Sky's channel list (awk.epgsky.com/hawk/linear/services/4101/1)
// and iptv-org/epg's sites/sky.com channel map.
export const REGIONS = {
  // What an Irish viewer with an aerial and Now's Sports membership (Sky Sports) and Sports Extra
  // membership (TNT Sports 1-4, Premier Sports 1-2) can watch. Irish feeds where Sky has them.
  ie: {
    timeZone: "Europe/Dublin",
    channels: [
      ["4007", "Sky Sports Main Event"],
      ["1010", "Sky Sports Premier League"],
      ["3840", "Sky Sports Football"],
      ["3940", "Sky Sports+"],
      ["1333", "Sky Sports Action"],
      ["1306", "Sky Sports F1"],
      ["3049", "Sky Sports Golf"],
      ["1285", "Sky Sports Tennis"],
      ["4090", "Sky Sports Mix"],
      ["3625", "TNT Sports 1"],
      ["3627", "TNT Sports 2"],
      ["3629", "TNT Sports 3"],
      ["4040", "TNT Sports 4"],
      // Irish feed: it has the Saturday 3pm Premier League games the UK feed (1289) can't show.
      ["1192", "Premier Sports 1"],
      ["1193", "Premier Sports 2"],
      ["2816", "RTÉ One"],
      ["1270", "RTÉ2"],
      ["4034", "TG4"],
      ["3881", "Virgin Media One"],
      ["1046", "Virgin Media Two"],
      ["2081", "BBC One NI"],
      ["3019", "BBC Two NI"],
      ["6510", "UTV"],
      ["6534", "ITV4"],
      ["1246", "Channel 4"],
      ["4058", "Channel 5"],
    ],
  },
  // The main UK sports and free-to-air channels, UK feeds.
  uk: {
    timeZone: "Europe/London",
    channels: [
      ["4002", "Sky Sports Main Event"],
      ["4010", "Sky Sports Premier League"],
      ["3939", "Sky Sports Football"],
      ["3940", "Sky Sports+"],
      ["4022", "Sky Sports Action"],
      ["3835", "Sky Sports F1"],
      ["4026", "Sky Sports Golf"],
      ["1284", "Sky Sports Tennis"],
      ["4090", "Sky Sports Mix"],
      ["3625", "TNT Sports 1"],
      ["3627", "TNT Sports 2"],
      ["3629", "TNT Sports 3"],
      ["4040", "TNT Sports 4"],
      ["1289", "Premier Sports 1"],
      ["1290", "Premier Sports 2"],
      ["3000", "BBC One"],
      ["2075", "BBC Two"],
      ["6504", "ITV1"],
      ["6534", "ITV4"],
      ["4075", "Channel 4"],
      ["4058", "Channel 5"],
    ],
  },
};


const SPORT_GENRE = 7;
const MATCHUP = / (v|vs|@) /i;

/**
 * The sports the app offers, in the order it shows them. The app builds its sport chips from this,
 * so adding one here adds it to the app without an app update.
 *
 * - id: what programmes are tagged with; keep it stable, as the app may remember it.
 * - codes: Sky's sport sub-genre codes, found by surveying live programmes.
 * - matchup: team sports also have live magazine shows ("Live: The Premier League Show"), so only
 *   keep titles with "v", "vs" or "@" in them.
 * - selectedByDefault: shown when the app starts, before the user changes anything.
 */
export const SPORTS = [
  { id: "Rugby", label: "Rugby", emoji: "🏉", codes: [13], matchup: true, selectedByDefault: true },
  // U+FE0F asks for the colour emoji: the web app otherwise draws ⚽ from a plain text font.
  { id: "Soccer", label: "Football", emoji: "⚽\uFE0F", codes: [8], matchup: true, selectedByDefault: true },
  { id: "Golf", label: "Golf", emoji: "⛳", codes: [9] },
  { id: "Tennis", label: "Tennis", emoji: "🎾", codes: [17] },
  { id: "Basketball", label: "Basketball", emoji: "🏀", codes: [4], matchup: true },
  { id: "Darts", label: "Darts", emoji: "🎯", codes: [19] },
  // Code 16 also covers pool ("Ultimate Pool").
  { id: "Snooker", label: "Snooker", emoji: "🎱", codes: [16] },
  // Matchups only, to leave out the many NFL studio shows ("NFL Fantasy", "NFL The Insiders").
  { id: "AmericanFootball", label: "NFL", emoji: "🏈", codes: [1], matchup: true },
];

/** What the app needs to show the sports: no matching rules. */
export const sportsForApp = () =>
  SPORTS.map(({ id, label, emoji, selectedByDefault }) => ({
    id,
    label,
    emoji,
    selectedByDefault: selectedByDefault === true,
  }));

const sportOf = (event) => SPORTS.find((sport) => sport.codes.includes(event.esg));

/**
 * The event's full title and its synopsis. Some feeds (Irish ones especially) cut a long title
 * and carry the rest over into the synopsis, up to its first sentence break:
 * "Live United Rugby..." + "...Championship: Leinster v Glasgow Warriors. Laya Arena hosts..."
 */
function titleAndSynopsis(event) {
  const title = event.t.trim();
  const synopsis = typeof event.sy === "string" ? event.sy.trim() : "";
  if (!title.endsWith("...") || !synopsis.startsWith("...")) return { title, synopsis };
  const carried = synopsis.slice(3);
  const end = carried.search(/\.(\s|$)/);
  const rest = end === -1 ? "" : carried.slice(end + 1).trim();
  const tail = (end === -1 ? carried : carried.slice(0, end)).trim();
  return { title: `${title.slice(0, -3).trim()} ${tail}`, synopsis: rest };
}

/** A Sky guide event as one of the app's live sport programmes, or null if it isn't one. */
export function toProgramme(event) {
  if (event?.eg !== SPORT_GENRE || typeof event.t !== "string" || !Number.isFinite(event.st)) return null;
  const { title, synopsis } = titleAndSynopsis(event);
  const live = /^live\b:?\s*(.+)$/i.exec(title);
  if (!live) return null; // Replays and highlights.
  const rest = live[1];

  const sport = sportOf(event);
  if (!sport || (sport.matchup && !MATCHUP.test(rest))) return null;

  // "SNF: Man City v Chelsea" -> competition "SNF", title "Man City v Chelsea".
  const prefixed = /^([^:]{1,25}):\s*(.+)$/.exec(rest);
  return {
    id: String(event.eid ?? event.st),
    title: prefixed ? prefixed[2].trim() : rest,
    competition: prefixed ? prefixed[1].trim() : null,
    sport: sport.id,
    description: synopsis || null,
    start: new Date(event.st * 1000).toISOString(),
    end: new Date((event.st + (event.d ?? 0)) * 1000).toISOString(),
  };
}

// en-CA formats as YYYY-MM-DD.
const localDate = (isoInstant, timeZone) =>
  new Intl.DateTimeFormat("en-CA", { timeZone }).format(new Date(isoInstant));

/**
 * Programmes in [region] (a REGIONS key) on [date] (YYYY-MM-DD, local time), one per event with
 * every channel showing it. Throws only if every channel fails; `complete` is false if some did.
 */
export async function liveSport(date, region = "ie") {
  const { timeZone, channels } = REGIONS[region];
  const day = date.replaceAll("-", "");
  const results = await Promise.allSettled(
    channels.map(async ([sid, name]) => {
      const response = await fetch(`${SKY_SCHEDULE}/${day}/${sid}`);
      if (!response.ok) throw new Error(`${name}: ${response.status}`);
      const json = await response.json();
      return { name, events: json?.schedule?.[0]?.events ?? [] };
    }),
  );

  const failures = results.filter((r) => r.status === "rejected").map((r) => String(r.reason?.message ?? r.reason));
  if (failures.length === results.length) throw new Error(`Sky guide unavailable: ${failures[0]}`);
  if (failures.length) console.error(`Sky guide: ${failures.length} channel(s) failed: ${failures.join("; ")}`);

  // The same event is often on two channels at once (Main Event and Premier League, say).
  const byEvent = new Map();
  for (const result of results) {
    if (result.status !== "fulfilled") continue;
    for (const event of result.value.events) {
      const programme = toProgramme(event);
      // A day's schedule also has whatever started the evening before.
      if (!programme || localDate(programme.start, timeZone) !== date) continue;
      const key = `${programme.title}|${programme.start}`;
      const existing = byEvent.get(key);
      if (!existing) {
        byEvent.set(key, { ...programme, channels: [result.value.name] });
      } else if (!existing.channels.includes(result.value.name)) {
        existing.channels.push(result.value.name);
      }
    }
  }
  const programmes = [...byEvent.values()].sort((a, b) => a.start.localeCompare(b.start));
  return { programmes, complete: failures.length === 0 };
}
