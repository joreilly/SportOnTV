import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { REGIONS, SPORTS, liveSport, sportsForApp, toProgramme } from "../src/epg.js";

// 2026-12-12 17:00 UTC
const ST = 1797094800;
const event = (overrides) => ({
  eid: "E1",
  t: "Live SNF: Man City v Chelsea",
  sy: "Enzo Maresca's City welcome Chelsea to the Etihad. ",
  st: ST,
  d: 9900,
  eg: 7,
  esg: 8,
  ...overrides,
});

test("parses a live match into title, competition and sport", () => {
  assert.deepEqual(toProgramme(event()), {
    id: "E1",
    title: "Man City v Chelsea",
    competition: "SNF",
    sport: "Soccer",
    description: "Enzo Maresca's City welcome Chelsea to the Etihad.",
    start: "2026-12-12T17:00:00.000Z",
    end: "2026-12-12T19:45:00.000Z",
  });
});

test("handles 'Live:' with and without a competition prefix", () => {
  assert.equal(toProgramme(event({ t: "Live: Exeter W v Harlequins W", esg: 13 })).title, "Exeter W v Harlequins W");
  assert.equal(toProgramme(event({ t: "Live: Exeter W v Harlequins W", esg: 13 })).competition, null);
  const nba = toProgramme(event({ t: "Live NBA: Spurs @ Cavaliers", esg: 4 }));
  assert.equal(nba.sport, "Basketball");
  assert.equal(nba.competition, "NBA");
  assert.equal(nba.title, "Spurs @ Cavaliers");
});

test("rejoins a title Sky cut short and carried into the synopsis", () => {
  const leinster = toProgramme(
    event({
      t: "Live United Rugby...",
      sy: "...Championship: Leinster v Glasgow Warriors. Laya Arena hosts this URC encounter.",
      esg: 13,
    }),
  );
  assert.equal(leinster.competition, "United Rugby Championship");
  assert.equal(leinster.title, "Leinster v Glasgow Warriors");
  assert.equal(leinster.description, "Laya Arena hosts this URC encounter.");

  const noRest = toProgramme(event({ t: "Live United Rugby...", sy: "...Championship: Connacht v Edinburgh", esg: 13 }));
  assert.equal(noRest.title, "Connacht v Edinburgh");
  assert.equal(noRest.description, null);
});

test("sends the app each sport's label, emoji and default, without the matching rules", () => {
  assert.deepEqual(sportsForApp()[1], { id: "Soccer", label: "Football", emoji: "⚽\uFE0F", selectedByDefault: true });
  assert.deepEqual(sportsForApp()[2], { id: "Golf", label: "Golf", emoji: "⛳", selectedByDefault: false });
  assert.equal(sportsForApp().length, SPORTS.length);
});

test("has no description when Sky gives none", () => {
  assert.equal(toProgramme(event({ sy: undefined })).description, null);
  assert.equal(toProgramme(event({ sy: "  " })).description, null);
});

test("keeps individual sports without a matchup", () => {
  assert.equal(toProgramme(event({ t: "Live DP World Tour Golf", esg: 9 })).sport, "Golf");
  assert.equal(toProgramme(event({ t: "Live: ATP Next Gen Final", esg: 17 })).sport, "Tennis");
});

test("recognises darts, snooker and NFL matches", () => {
  assert.equal(toProgramme(event({ t: "Live World Darts Championship", esg: 19 })).sport, "Darts");
  assert.equal(toProgramme(event({ t: "Live Snooker: Scottish Open", esg: 16 })).sport, "Snooker");
  const nfl = toProgramme(event({ t: "Live NFL Rams @ 49ers", esg: 1 }));
  assert.equal(nfl.sport, "AmericanFootball");
  assert.equal(nfl.title, "NFL Rams @ 49ers");
});

test("no longer offers motorsport", () => {
  assert.equal(toProgramme(event({ t: "Live F1: Australian Grand Prix", esg: 99 })), null);
});

test("leaves out replays, magazine shows, other sports and non-sport", () => {
  for (const e of [
    event({ t: "NFL Vikings @ Patriots", esg: 1 }), // Not live
    event({ t: "EFL: Stoke City v West Brom" }), // Replay
    event({ t: "Live: The Premier League Show" }), // Magazine show
    event({ t: "Live: Alpine Skiing World Cup", esg: 15 }), // Sport the app doesn't have
    event({ t: "Live NFL Fantasy", esg: 1 }), // NFL studio show
    event({ t: "Live At The Apollo", eg: 3, esg: 2 }), // Comedy
  ]) {
    assert.equal(toProgramme(e), null, e.t);
  }
});

let schedules;
let calls;

beforeEach(() => {
  calls = [];
  schedules = {};
  globalThis.fetch = async (url) => {
    calls.push(url);
    const sid = url.split("/").pop();
    if (schedules[sid] === "fail") return new Response("nope", { status: 500 });
    return Response.json({ schedule: [{ events: schedules[sid] ?? [] }] });
  };
});

test("fetches every channel for the day and merges simulcasts", async () => {
  schedules["4007"] = [event({ eid: "A" })];
  schedules["1010"] = [event({ eid: "B" })];
  schedules["3625"] = [event({ eid: "C", t: "Live: Leicester Tigers v Sale", esg: 13, st: ST - 3600 })];

  const { programmes, complete } = await liveSport("2026-12-12");

  assert.equal(calls.length, REGIONS.ie.channels.length);
  assert.ok(calls.every((url) => url.includes("/schedule/20261212/")));
  assert.equal(complete, true);
  assert.deepEqual(
    programmes.map((p) => [p.title, p.channels]),
    [
      ["Leicester Tigers v Sale", ["TNT Sports 1"]],
      ["Man City v Chelsea", ["Sky Sports Main Event", "Sky Sports Premier League"]],
    ],
  );
});

test("leaves out programmes that started the evening before", async () => {
  schedules["4007"] = [
    event({ eid: "last-night", t: "Live: River Plate v Rosario Central", st: ST - 18.5 * 3600 }), // 22:30 on the 11th
    event({ eid: "today" }),
  ];

  const { programmes } = await liveSport("2026-12-12");

  assert.deepEqual(programmes.map((p) => p.id), ["today"]);
});

test("uses Irish time for the day boundary", async () => {
  // 00:30 Irish time on 1 July is 23:30 UTC on 30 June.
  schedules["4007"] = [event({ st: Date.UTC(2026, 5, 30, 23, 30) / 1000 })];

  assert.equal((await liveSport("2026-07-01")).programmes.length, 1);
  assert.equal((await liveSport("2026-06-30")).programmes.length, 0);
});

test("uses the UK's own channel feeds for the UK", async () => {
  schedules["1192"] = [event({ eid: "ie", t: "Live Premier League: Liverpool v Leeds" })]; // Premier Sports 1 (IE)
  schedules["1289"] = [event({ eid: "uk", t: "Live Champions Cup: Leicester v Clermont", esg: 13 })]; // (UK)

  const uk = await liveSport("2026-12-12", "uk");

  assert.equal(calls.length, REGIONS.uk.channels.length);
  assert.deepEqual(uk.programmes.map((p) => [p.id, p.channels]), [["uk", ["Premier Sports 1"]]]);
  assert.deepEqual((await liveSport("2026-12-12", "ie")).programmes.map((p) => p.id), ["ie"]);
});

test("returns what it can when some channels fail", async () => {
  schedules["4007"] = [event()];
  schedules["1010"] = "fail";

  const { programmes, complete } = await liveSport("2026-12-12");

  assert.equal(programmes.length, 1);
  assert.equal(complete, false);
});

test("throws when every channel fails", async () => {
  for (const [sid] of REGIONS.ie.channels) schedules[sid] = "fail";

  await assert.rejects(liveSport("2026-12-12"));
});
