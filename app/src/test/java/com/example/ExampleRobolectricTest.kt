package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.MatchCategory
import com.example.data.network.M3uParser
import com.example.data.repository.MatchesRepository
import com.example.data.repository.MusicRepository
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read app name from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("CricPlay", appName)
  }

  @Test
  fun `m3u parser extracts channel metadata and vlc options`() {
    val sample = """
      #EXTM3U
      #EXTINF:-1 tvg-id="tsports" tvg-logo="https://example.com/logo.png" group-title="Sports",T Sports HD
      #EXTVLCOPT:http-user-agent=CricPlayAgent/1.0
      #EXTVLCOPT:http-referrer=https://example.com
      https://example.com/stream.m3u8
    """.trimIndent()

    val channels = M3uParser.parse(sample)
    assertEquals(1, channels.size)
    assertEquals("T Sports HD", channels[0].name)
    assertEquals("Sports", channels[0].group)
    assertEquals("https://example.com/stream.m3u8", channels[0].streamUrl)
    assertEquals("CricPlayAgent/1.0", channels[0].userAgent)
    assertEquals("https://example.com", channels[0].referrer)
  }

  @Test
  fun `music repository skips jiosaavn webpage urls when downloadUrl is missing`() {
    val summaryJson = """
      {
        "success": true,
        "data": {
          "songs": {
            "results": [
              {
                "id": "abc123",
                "title": "Tum Hi Ho",
                "type": "song",
                "url": "https://www.jiosaavn.com/song/tum-hi-ho/abc123"
              }
            ]
          }
        }
      }
    """.trimIndent()

    val tracks = MusicRepository().parseSearchSongsResponse(summaryJson)
    assertTrue(tracks.isEmpty())
  }

  @Test
  fun `music repository selects highest quality audio url and upgrades saavncdn to https`() {
    val songsJson = """
      {
        "success": true,
        "data": {
          "results": [
            {
              "id": "song42",
              "name": "Kesariya",
              "type": "song",
              "duration": 268,
              "artists": {
                "primary": [
                  { "name": "Arijit Singh" }
                ]
              },
              "image": [
                { "quality": "500x500", "url": "http://c.saavncdn.com/cover.jpg" }
              ],
              "downloadUrl": [
                { "quality": "96kbps", "url": "http://aac.saavncdn.com/96.mp4" },
                { "quality": "320kbps", "url": "http://aac.saavncdn.com/320.mp4" },
                { "quality": "160kbps", "url": "http://aac.saavncdn.com/160.mp4" }
              ]
            }
          ]
        }
      }
    """.trimIndent()

    val tracks = MusicRepository().parseSearchSongsResponse(songsJson)
    assertEquals(1, tracks.size)
    assertEquals("Kesariya", tracks[0].title)
    assertEquals("Arijit Singh", tracks[0].artist)
    assertEquals("https://aac.saavncdn.com/320.mp4", tracks[0].audioUrl)
    assertEquals("https://c.saavncdn.com/cover.jpg", tracks[0].imageUrl)
  }

  @Test
  fun `matches repository parses epoch and relative start times and formats countdown`() {
    val now = 1_764_240_000_000L
    val futureEpochSeconds = (now / 1000L) + 5_430L
    val epochJson = JSONObject().apply {
      put("start_timestamp", futureEpochSeconds)
    }
    val (parsedEpoch, labelEpoch) = MatchesRepository().resolveMatchTiming(
      obj = epochJson,
      category = MatchCategory.UPCOMING,
      statusRaw = "Upcoming",
      nowMillis = now
    )
    assertEquals(futureEpochSeconds * 1000L, parsedEpoch)
    assertTrue(labelEpoch.isNotBlank())

    val relativeJson = JSONObject().apply {
      put("starts_in", "1h 30m 15s")
      put("time", "8:00 PM")
    }
    val (parsedRel, _) = MatchesRepository().resolveMatchTiming(
      obj = relativeJson,
      category = MatchCategory.LIVE,
      statusRaw = "Live",
      nowMillis = now
    )
    assertNotNull(parsedRel)
    assertEquals(now + 5415_000L, parsedRel)
  }

  @Test
  fun `matches repository parses upcoming times countdowns and categories`() {
    val nowCal = java.util.Calendar.getInstance().apply {
      set(java.util.Calendar.HOUR_OF_DAY, 10)
      set(java.util.Calendar.MINUTE, 0)
      set(java.util.Calendar.SECOND, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val nowMillis = nowCal.timeInMillis
    val dateFmt = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.US)
    val todayStr = dateFmt.format(nowCal.time)

    val tomorrowCal = (nowCal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, 1) }
    val tomorrowStr = dateFmt.format(tomorrowCal.time)

    val yesterdayCal = (nowCal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }
    val yesterdayStr = dateFmt.format(yesterdayCal.time)

    val realNowCal = java.util.Calendar.getInstance()
    val todayTimeStr = if (realNowCal.get(java.util.Calendar.HOUR_OF_DAY) >= 19) {
      val safeCal = (realNowCal.clone() as java.util.Calendar).apply {
        add(java.util.Calendar.HOUR_OF_DAY, -1)
      }
      java.text.SimpleDateFormat("hh:mma", java.util.Locale.US).format(safeCal.time).lowercase(java.util.Locale.US)
    } else {
      "11:50pm"
    }

    val json = """
      {
        "matches": [
          {
            "id": "m_live",
            "team1": "Australia",
            "team2": "England",
            "status": "Live",
            "hls_url": "https://cdn.example.com/live/aus_eng.m3u8",
            "mpd_url": "https://cdn.example.com/live/aus_eng.mpd",
            "drm": {
              "scheme": "clearkey",
              "clearkey": "1234567890abcdef1234567890abcdef:fedcba0987654321fedcba0987654321"
            }
          },
          {
            "id": "m_today",
            "team1": "Pakistan A",
            "team2": "Bangladesh A",
            "date": "$todayStr",
            "time": "$todayTimeStr",
            "status": "Upcoming"
          },
          {
            "id": "m_tomorrow",
            "team1": "India",
            "team2": "South Africa",
            "date": "$tomorrowStr",
            "time": "07:30 PM IST",
            "status": "Scheduled"
          },
          {
            "id": "m_ended",
            "team1": "New Zealand",
            "team2": "Sri Lanka",
            "date": "$yesterdayStr",
            "time": "02:00 PM",
            "status": "Upcoming"
          }
        ]
      }
    """.trimIndent()

    val matches = MatchesRepository().parseMatchesJson(json)
    assertEquals(4, matches.size)

    val liveMatch = matches.first { it.id == "m_live" }
    val hlsStream = liveMatch.streams.first { it.url.contains(".m3u8") }
    org.junit.Assert.assertFalse(hlsStream.isWebEmbed)
    org.junit.Assert.assertNull(hlsStream.drmScheme)

    val todayMatch = matches.first { it.id == "m_today" }
    assertEquals(MatchCategory.TODAY, todayMatch.category)
    assertNotNull(todayMatch.startTimeMillis)
    assertTrue(com.example.ui.screens.matchesCategory(todayMatch, MatchCategory.TODAY, nowMillis))
    assertTrue(com.example.ui.screens.matchesCategory(todayMatch, MatchCategory.UPCOMING, nowMillis))

    val tomorrowMatch = matches.first { it.id == "m_tomorrow" }
    assertEquals(MatchCategory.TOMORROW, tomorrowMatch.category)
    assertNotNull(tomorrowMatch.startTimeMillis)
    assertTrue(com.example.ui.screens.matchesCategory(tomorrowMatch, MatchCategory.TOMORROW, nowMillis))
    assertTrue(com.example.ui.screens.matchesCategory(tomorrowMatch, MatchCategory.UPCOMING, nowMillis))

    val endedMatch = matches.first { it.id == "m_ended" }
    assertEquals(MatchCategory.ENDED, endedMatch.category)
    assertTrue(com.example.ui.screens.matchesCategory(endedMatch, MatchCategory.ENDED, nowMillis))
  }

  @Test
  fun `matches repository parses starting in text and iso microseconds`() {
    val now = 1_764_240_000_000L
    val relObj = JSONObject().apply {
      put("status", "Match Starting in 1:09:39")
    }
    val (relMillis, relLabel) = MatchesRepository().resolveMatchTiming(
      obj = relObj,
      category = MatchCategory.UPCOMING,
      statusRaw = "Match Starting in 1:09:39",
      nowMillis = now
    )
    assertNotNull(relMillis)
    assertEquals(now + 4179_000L, relMillis)
    assertTrue(relLabel.isNotBlank())

    val isoObj = JSONObject().apply {
      put("start_time", "2026-11-28T14:15:00.000000Z")
    }
    val (isoMillis, _) = MatchesRepository().resolveMatchTiming(
      obj = isoObj,
      category = MatchCategory.UPCOMING,
      statusRaw = "Upcoming",
      nowMillis = now
    )
    assertNotNull(isoMillis)
  }

  @Test
  fun `matches repository parses mukullive api feed schema with counts and hls servers`() {
    val sampleJson = """
      {
        "ok": true,
        "counts": {"live": 6, "upcoming": 44, "today": 24, "tomorrow": 21, "finished": 0, "returned": 50},
        "matches": [
          {
            "id": 792,
            "status": "live",
            "statusLabel": "LIVE চলছে",
            "statusDetail": "53 মিনিট চলছে",
            "dayBucket": "today",
            "dayLabel": "আজকে",
            "sport": "Boxing",
            "league": "WWE",
            "title": "WWE SmackDown",
            "teamA": {"name": "SmackDown", "logo": "https://example.com/a.png"},
            "teamB": {"name": "RAW", "logo": "https://example.com/b.png"},
            "dateUtc": "27/11/2026",
            "timeUtc": "11:00:00",
            "startsAtUtc": "2026-11-27T11:00:00.000Z",
            "dhakaTime": "27 Nov, 05:00 pm BDT",
            "servers": [
              {
                "name": "Cricfy WWE",
                "type": "hls",
                "directUrl": "https://chatgpt.hereisman.net/playlist/58881/load-playlist",
                "proxyUrl": "https://mukullive.ai.studio/api/stream-proxy?url=https%3A%2F%2Fchatgpt.hereisman.net%2Fplaylist%2F58881%2Fload-playlist",
                "rawLink": "https://chatgpt.hereisman.net/playlist/58881/load-playlist?|Referer=https://gooz.aapmains.net",
                "headers": {"Referer": "https://gooz.aapmains.net"}
              },
              {
                "name": "Cricfy Token",
                "type": "token",
                "directUrl": "",
                "proxyUrl": null,
                "rawLink": "",
                "tokenApi": "{\"api\":\"https://taifood-blog.asia/embed/wwe\"}"
              },
              {
                "name": "SonyLiv (ENG)",
                "type": "hls",
                "directUrl": "https://liveakmt-p-md.slivcdn.com/hls/live/master.m3u8",
                "proxyUrl": "https://mukullive.ai.studio/api/stream-proxy?url=https%3A%2F%2Fliveakmt-p-md.slivcdn.com%2Fhls%2Flive%2Fmaster.m3u8",
                "headers": {"User-Agent": "User-Agent=Mozilla/5.0 Firefox/150.0&Referer=https://www.sonyliv.com/&Origin=https://www.sonyliv.com"}
              }
            ]
          }
        ]
      }
    """.trimIndent()

    val feed = MatchesRepository().parseMatchesFeedJson(sampleJson)
    assertNotNull(feed.counts)
    assertEquals(6, feed.counts?.live)
    assertEquals(24, feed.counts?.today)
    assertEquals(21, feed.counts?.tomorrow)
    assertEquals(44, feed.counts?.upcoming)
    assertEquals(1, feed.matches.size)

    val match = feed.matches[0]
    assertEquals("53 মিনিট চলছে", match.statusText)
    assertEquals("LIVE চলছে", match.statusLabel)
    assertEquals("আজকে", match.dayLabel)
    assertEquals("27 Nov, 05:00 pm BDT", match.timeLabel)
    assertEquals(2, match.streams.size)

    val wwe = match.streams[0]
    assertEquals("https://chatgpt.hereisman.net/playlist/58881/load-playlist", wwe.url)
    assertEquals("hls", wwe.streamType)
    assertEquals("https://gooz.aapmains.net", wwe.referrer)
    assertNotNull(wwe.proxyUrl)

    val sony = match.streams[1]
    assertEquals("Mozilla/5.0 Firefox/150.0", sony.userAgent)
    assertEquals("https://www.sonyliv.com/", sony.referrer)
    assertEquals("https://www.sonyliv.com", sony.origin)
  }

  @Test
  fun `scores repository parses cockpit worldcup json into cricket and football scoreboards`() {
    val cockpitPayload = """
      {
        "data": {
          "cricket": [
            {
              "id": "wc_cric_1",
              "tournament": "World Cup 2026",
              "status": "in_progress",
              "statusText": "Bangladesh need 24 runs from 15 balls",
              "team1": {
                "name": "India",
                "logo": "/flags/ind.png",
                "innings": [{"runs": 182, "wickets": 6, "overs": "20.0"}]
              },
              "team2": {
                "name": "Bangladesh",
                "logo": "/flags/ban.png",
                "runs": "159",
                "wickets": "5",
                "overs": "17.3",
                "isBatting": true
              },
              "venue": "Mirpur Sher-e-Bangla Stadium"
            },
            {
              "id": "wc_cric_2",
              "tournament": "World Cup",
              "status": "scheduled",
              "team1": "Pakistan",
              "team2": "Sri Lanka",
              "startTime": 1795800000
            }
          ],
          "football": [
            {
              "id": "wc_foot_1",
              "tournament": "World Cup",
              "status": "live",
              "minute": "67'",
              "home": {"name": "Argentina", "goals": "2", "logo": "https://cdn.example.com/arg.png"},
              "away": {"name": "France", "goals": "1", "logo": "//cdn.example.com/fra.png"}
            }
          ]
        }
      }
    """.trimIndent()

    val feed = com.example.data.repository.ScoresRepository().parseCockpitScoresJson(cockpitPayload)
    assertEquals(2, feed.cricket.size)
    assertEquals(1, feed.football.size)

    val c1 = feed.cricket.first { it.id == "wc_cric_1" }
    assertEquals("182/6 (20.0 ov)", c1.team1Score)
    assertEquals("159/5 (17.3 ov)", c1.team2Score)
    assertTrue(c1.team2Active)
    assertEquals("https://cockpit.ctgmovies.com/flags/ind.png", c1.team1Logo)
    assertEquals("https://cockpit.ctgmovies.com/flags/ban.png", c1.team2Logo)
    assertEquals(com.example.data.model.ScoreStatus.LIVE, c1.status)
    assertEquals("Bangladesh need 24 runs from 15 balls", c1.statusText)

    val c2 = feed.cricket.first { it.id == "wc_cric_2" }
    assertEquals(com.example.data.model.ScoreSportType.CRICKET, c2.sport)
    assertEquals(com.example.data.model.ScoreStatus.UPCOMING, c2.status)
    assertTrue(c2.timeLabel.isNotBlank())

    val f1 = feed.football[0]
    assertEquals("Argentina", f1.team1)
    assertEquals("France", f1.team2)
    assertEquals("2", f1.team1Score)
    assertEquals("1", f1.team2Score)
    assertEquals("https://cdn.example.com/fra.png", f1.team2Logo)
    assertEquals("67'", f1.statusText)

    val nestedPayload = """
      {
        "scores": [
          {
            "id": "nested_cric",
            "sport": "cricket",
            "teams": ["Australia", "England"],
            "status": "in_play",
            "score": {
              "team1": {"runs": 192, "wickets": 3, "overs": "19.2"},
              "team2": {"runs": 165, "wickets": 8, "overs": "20.0"}
            }
          }
        ]
      }
    """.trimIndent()
    val nestedFeed = com.example.data.repository.ScoresRepository().parseCockpitScoresJson(nestedPayload)
    assertEquals(1, nestedFeed.cricket.size)
    assertEquals("Australia", nestedFeed.cricket[0].team1)
    assertEquals("England", nestedFeed.cricket[0].team2)
    assertEquals("192/3 (19.2 ov)", nestedFeed.cricket[0].team1Score)
    assertEquals("165/8 (20.0 ov)", nestedFeed.cricket[0].team2Score)
    assertEquals(com.example.data.model.ScoreStatus.LIVE, nestedFeed.cricket[0].status)
  }

  @Test
  fun `livescore api parser parses cricket football tennis basketball hockey and stage search payloads`() {
    val cricketJson = """
      {
        "pageProps": {
          "initialData": {
            "Stages": [
              {
                "Snm": "T20 Series",
                "Cnm": "International",
                "Events": [
                  {
                    "Eid": "crk1",
                    "Eps": "2nd Innings",
                    "Epr": 1,
                    "Esd": 20261205140000,
                    "Ebat": 2,
                    "ECo": "Bangladesh need 22 runs in 12 balls",
                    "T1": [{"Nm": "India", "Img": "ind.png"}],
                    "T2": [{"Nm": "Bangladesh", "Img": "ban.png"}],
                    "Tr1C1": 185, "Tr1CW1": 6, "Tr1CO1": "20.0",
                    "Tr2C1": 164, "Tr2CW1": 5, "Tr2CO1": "18.0"
                  }
                ]
              }
            ]
          }
        }
      }
    """.trimIndent()
    val cricketItems = com.example.data.repository.LiveScoreApiParser.parseLiveScorePayload(
      cricketJson,
      com.example.data.model.ScoreSportType.CRICKET
    )
    assertEquals(1, cricketItems.size)
    assertEquals("185/6 (20.0 ov)", cricketItems[0].team1Score)
    assertEquals("164/5 (18.0 ov)", cricketItems[0].team2Score)
    assertTrue(cricketItems[0].team2Active)
    assertEquals("Bangladesh need 22 runs in 12 balls", cricketItems[0].matchNote)

    val tennisJson = """
      {
        "pageProps": {
          "initialData": {
            "Stages": [
              {
                "Snm": "ATP Finals",
                "Cnm": "ATP",
                "Events": [
                  {
                    "Eid": "ten1",
                    "Eps": "3rd Set",
                    "Epr": 1,
                    "Esrv": 1,
                    "T1": [{"Nm": "Carlos Alcaraz"}],
                    "T2": [{"Nm": "Jannik Sinner"}],
                    "Tr1": "1", "Tr2": "1",
                    "Tr1S1": "6", "Tr2S1": "4",
                    "Tr1S2": "3", "Tr2S2": "6",
                    "Tr1S3": "5", "Tr2S3": "3",
                    "Tr1G": "30", "Tr2G": "15"
                  }
                ]
              }
            ]
          }
        }
      }
    """.trimIndent()
    val tennisItems = com.example.data.repository.LiveScoreApiParser.parseLiveScorePayload(
      tennisJson,
      com.example.data.model.ScoreSportType.TENNIS
    )
    assertEquals(1, tennisItems.size)
    assertEquals("1 (6 3 5)", tennisItems[0].team1Score)
    assertEquals("Sets: 6-4  •  3-6  •  5-3", tennisItems[0].periodScores)
    assertTrue(tennisItems[0].team1Active)

    val basketballJson = """
      {
        "pageProps": {
          "initialData": {
            "Stages": [
              {
                "Snm": "NBA",
                "Cnm": "USA",
                "Events": [
                  {
                    "Eid": "nba1",
                    "Eps": "Q4",
                    "Epr": 1,
                    "T1": [{"Nm": "Lakers"}],
                    "T2": [{"Nm": "Celtics"}],
                    "Tr1": "108", "Tr2": "104",
                    "Tr1Q1": "28", "Tr2Q1": "24",
                    "Tr1Q2": "26", "Tr2Q2": "30"
                  }
                ]
              }
            ]
          }
        }
      }
    """.trimIndent()
    val bballItems = com.example.data.repository.LiveScoreApiParser.parseLiveScorePayload(
      basketballJson,
      com.example.data.model.ScoreSportType.BASKETBALL
    )
    assertEquals(1, bballItems.size)
    assertEquals("108", bballItems[0].team1Score)
    assertEquals("Q1 28-24 • Q2 26-30", bballItems[0].periodScores)

    val hockeyJson = """
      {
        "pageProps": {
          "initialData": {
            "Stages": [
              {
                "Snm": "NHL",
                "Cnm": "USA",
                "Events": [
                  {
                    "Eid": "nhl1",
                    "Eps": "P3",
                    "Epr": 1,
                    "T1": [{"Nm": "Bruins"}],
                    "T2": [{"Nm": "Rangers"}],
                    "Tr1": "3", "Tr2": "2",
                    "Tr1P1": "1", "Tr2P1": "1",
                    "Tr1P2": "2", "Tr2P2": "0"
                  }
                ]
              }
            ]
          }
        }
      }
    """.trimIndent()
    val hockeyItems = com.example.data.repository.LiveScoreApiParser.parseLiveScorePayload(
      hockeyJson,
      com.example.data.model.ScoreSportType.HOCKEY
    )
    assertEquals(1, hockeyItems.size)
    assertEquals("P1 1-1 • P2 2-0", hockeyItems[0].periodScores)

    val stageSearchJson = """
      {
        "Stages": [
          {"Sid": "77", "Snm": "Premier League", "Cnm": "England", "Img": "pl.png"},
          {"Sid": "88", "Snm": "Champions League", "Cnm": "Europe"}
        ]
      }
    """.trimIndent()
    val stages = com.example.data.repository.LiveScoreApiParser.parseSoccerStageSearchJson(stageSearchJson)
    assertEquals(2, stages.size)
    assertEquals("Premier League", stages[0].name)
    assertEquals("https://lsm-static-prod.livescore.com/medium/pl.png", stages[0].logoUrl)
  }

  @Test
  fun `movielinkbd parser parses home sections filtering adult and parses detail streams episodes and cast`() {
    val homeJson = """
      {
        "ok": true,
        "sections": [
          {
            "title": "🎬 24 Hour New Added",
            "items": [
              {
                "id": "mv_old",
                "title": "Older Release",
                "year": "2024",
                "type": "movie",
                "path": "/movie/older-release",
                "poster": "https://cdn.example.com/old.jpg",
                "quality": "1080p",
                "rating": "7.8",
                "langs": "Hindi",
                "ts": 1700000100
              },
              {
                "id": "mv_new",
                "title": "Brand New Blockbuster",
                "year": "2026",
                "type": "movie",
                "path": "/movie/brand-new",
                "poster": "/img/new.jpg",
                "quality": "WEB-DL",
                "note": "New Added",
                "rating": 8.7,
                "langs": "Bangla, Hindi",
                "ts": 1796500000
              }
            ]
          },
          {
            "title": "🔞 18+ Adult",
            "items": [
              {
                "id": "restricted_1",
                "title": "Restricted Film",
                "path": "/movie/restricted"
              }
            ]
          },
          {
            "title": "🔥 Top 10 Trending",
            "items": [
              {
                "id": "top_1",
                "title": "Hit One",
                "year": "2025",
                "path": "/movie/hit-one",
                "ts": 1700000000
              },
              {
                "id": "top_2",
                "title": "Hit Two",
                "year": "2026",
                "path": "/movie/hit-two",
                "ts": 1796500000
              }
            ]
          }
        ]
      }
    """.trimIndent()

    val sections = com.example.data.repository.MovieLinkBdParser.parseHomeSections(homeJson)
    assertEquals(2, sections.size)
    assertEquals("24 Hour New Added", sections[0].title)
    // Newest ts first in non-Top-10 sections
    assertEquals(listOf("mv_new", "mv_old"), sections[0].items.map { it.id })
    assertEquals("https://movielinkbd-api-nine.vercel.app/img/new.jpg", sections[0].items[0].posterUrl)
    // Top 10 preserves rank order (#1 then #2)
    assertEquals(listOf("top_1", "top_2"), sections[1].items.map { it.id })

    val detailJson = """
      {
        "ok": true,
        "title": "Squid Game",
        "year": "2025",
        "path": "/series/squid-game",
        "poster": "https://cdn.example.com/poster.jpg",
        "storyline": "High stakes survival thriller.",
        "genres": ["Thriller", "Drama"],
        "meta": {
          "imdb": "8.5/10",
          "language": "Korean, English",
          "resolution": "1080p | WEB-DL",
          "released": "2025-12-26"
        },
        "screenshots": [
          "https://cdn.example.com/shot1.jpg",
          "https://cdn.example.com/shot2.jpg"
        ],
        "cast": [
          {"name": "Lee Jung-jae", "character": "Seong Gi-hun", "photo": "https://cdn.example.com/lee.jpg"}
        ],
        "stream": {
          "master": "https://hls1.example.com/v/abc/master.m3u8",
          "hlsPool": ["https://hls1.example.com", "https://hls2.example.com"],
          "mp4": "https://mp4.example.com/video.mp4",
          "episodes": [
            {"number": 1, "label": "Bread and Lottery", "master": "https://hls1.example.com/ep1/master.m3u8"},
            {"number": 2, "label": "Halloween Party", "master": "https://hls1.example.com/ep2/master.m3u8"}
          ]
        },
        "related": [
          {"id": "rel_1", "title": "Alice in Borderland", "year": "2025", "path": "/series/alice", "ts": 1750000000}
        ]
      }
    """.trimIndent()

    val detail = com.example.data.repository.MovieLinkBdParser.parseDetailPayload("sg_1", detailJson)
    assertEquals("Squid Game", detail.title)
    assertEquals("https://cdn.example.com/shot1.jpg", detail.backdropUrl)
    assertEquals(2, detail.screenshots.size)
    assertEquals(1, detail.cast.size)
    assertEquals("Lee Jung-jae", detail.cast[0].name)
    assertEquals(3, detail.streams.size) // master + 1 mirror + mp4 (no web embed)
    assertTrue(detail.streams.none { it.isWebEmbed })
    assertEquals("https://hls1.example.com/v/abc/master.m3u8", detail.streams[0].url)
    assertEquals("hls", detail.streams[0].streamType)
    assertEquals("https://hls2.example.com/v/abc/master.m3u8", detail.streams[1].url)
    assertEquals("hls", detail.streams[1].streamType)
    assertEquals("mp4", detail.streams[2].streamType)
    assertEquals(2, detail.episodes.size)
    assertEquals("https://hls1.example.com/ep1/master.m3u8", detail.episodes[0].streams[0].url)
    assertEquals("hls", detail.episodes[0].streams[0].streamType)
    assertEquals(1, detail.related.size)
    assertEquals("Alice in Borderland", detail.related[0].title)
  }

  @Test
  fun testMovieLinkBdPlayHtmlParserExtractsDirectStreamsAndFiltersSubtitles() {
    val playHtml = """
      <!doctype html>
      <html>
        <head><script src="https://cdn.jsdelivr.net/npm/hls.js@1/dist/hls.min.js"></script></head>
        <body>
          <video id="p"></video>
          <select id="ep">
            <option value="https://hls.newcdn.autos/m/ep1_token">Episode 1</option>
            <option value="https://hls.newcdn.autos/m/ep2_token">Episode 2</option>
          </select>
          <select id="sub">
            <option value="https://hls.newcdn.autos/vsub/en_sub.jpg">English</option>
          </select>
          <script>
            var V=document.getElementById('p'),H=null,U="https://hls.newcdn.autos/m/main_token";
          </script>
        </body>
      </html>
    """.trimIndent()

    val (streams, episodes) = com.example.data.repository.MovieLinkBdParser.parsePlayHtmlForStreams(playHtml)
    assertTrue(streams.isNotEmpty())
    assertTrue(streams.all { !it.isWebEmbed && it.streamType == "hls" })
    assertEquals("https://hls.newcdn.autos/m/main_token", streams[0].url)
    assertTrue(streams.none { it.url.contains("/vsub/") || it.url.endsWith(".jpg") || it.url.contains("hls.min.js") })
    assertEquals(2, episodes.size)
    assertEquals("Episode 1", episodes[0].title)
    assertEquals("https://hls.newcdn.autos/m/ep1_token", episodes[0].streams[0].url)
    assertEquals("Episode 2", episodes[1].title)
    assertEquals("https://hls.newcdn.autos/m/ep2_token", episodes[1].streams[0].url)

    val full = com.example.data.repository.MovieLinkBdParser.parsePlayHtmlFull(playHtml)
    assertEquals(1, full.subtitles.size)
    assertEquals("English", full.subtitles[0].label)
    assertEquals("https://hls.newcdn.autos/vsub/en_sub.jpg", full.subtitles[0].url)
    assertEquals("en", full.subtitles[0].language)
  }

  @Test
  fun testMovieLinkBdStripsScrapedBoilerplateFromMetaAndStoryline() {
    val dirtyJson = """
      {
        "ok": true,
        "title": "Bachelor Point (2026) Watch Online MovieLinkBD",
        "year": "2026",
        "path": "/series/bachelor-point",
        "storyline": "Comedy drama series. MovieLinkBD Community Verdict DOWNLOAD LINKS Episode 135 Download",
        "meta": {
          "imdb": "8.9/10",
          "language": "Bangla MovieLinkBD Unlimited Downloads",
          "resolution": "1080p | 720p | 480p MovieLinkBD Community Verdict এই কনটেন্ট কেমন? একটি option টিক দিয়ে আপনার মতামত জানান। DOWNLOAD LINKS Episode 135 Download [720p • 281 MB]"
        },
        "stream": {
          "master": "https://hls.newcdn.autos/m/bp_master"
        }
      }
    """.trimIndent()

    val detail = com.example.data.repository.MovieLinkBdParser.parseDetailPayload("bp_1", dirtyJson)
    assertEquals("Bachelor Point (2026)", detail.title)
    assertEquals("1080p | 720p | 480p", detail.quality)
    assertEquals("Bangla", detail.languages)
    assertEquals("", detail.runtime)
    assertEquals("Comedy drama series.", detail.overview)
    assertEquals(1, detail.streams.size)
    assertEquals("Fast Stream • 1080p (HLS)", detail.streams[0].label)
  }

  @Test
  fun `offline download manager encodes and decodes music metadata json`() {
    val musicItem = com.example.data.model.OfflineDownloadItem(
      id = "mus-1",
      title = "Bangla Song",
      subtitle = "Artist • Album",
      posterUrl = "https://img.example.com/song.jpg",
      providerId = "music",
      quality = "320 kbps",
      serverName = "CricPlay Music",
      remoteUrl = "https://aac.saavncdn.com/123/song.mp4",
      localFilePath = "/data/user/0/com.example/files/bangla_song.m4a",
      mimeExt = "m4a",
      mediaType = com.example.data.model.DownloadMediaType.MUSIC,
      downloadedBytes = 5_000_000L,
      totalBytes = 10_000_000L,
      status = com.example.data.model.DownloadStatus.PAUSED,
      errorMessage = null,
      createdAtMillis = 1_700_000_000_000L,
      completedAtMillis = null
    )
    val videoItem = musicItem.copy(
      id = "vid-1",
      title = "Match Highlights",
      providerId = "youtube_video",
      quality = "720p MP4",
      mimeExt = "mp4",
      mediaType = com.example.data.model.DownloadMediaType.VIDEO
    )
    val encoded = com.example.data.download.OfflineDownloadManager.encodeMetadataJson(listOf(musicItem, videoItem))
    val decoded = com.example.data.download.OfflineDownloadManager.decodeMetadataJson(encoded)
    assertEquals(2, decoded.size)
    assertEquals(musicItem.id, decoded[0].id)
    assertEquals(musicItem.title, decoded[0].title)
    assertEquals(musicItem.status, decoded[0].status)
    assertEquals(musicItem.downloadedBytes, decoded[0].downloadedBytes)
    assertEquals(musicItem.totalBytes, decoded[0].totalBytes)
    assertEquals(musicItem.posterUrl, decoded[0].posterUrl)
    assertEquals(com.example.data.model.DownloadMediaType.MUSIC, decoded[0].mediaType)
    assertEquals(com.example.data.model.DownloadMediaType.VIDEO, decoded[1].mediaType)
  }

  @Test
  fun `ssyoutube repository parses convert response formats`() {
    val sampleResponse = JSONObject(
      """
      {
        "id": "Kc_cmgRDTy4",
        "meta": {
          "title": "Sample Video",
          "duration": "2:47"
        },
        "thumb": "https://i.ytimg.com/vi/Kc_cmgRDTy4/hqdefault.jpg",
        "url": [
          {
            "url": "https://du.sf-converter.com/convert?payload=mp3token",
            "ext": "mp3",
            "name": "MP3",
            "quality": "192",
            "isConverterUI": true
          },
          {
            "url": "https://du.sf-converter.com/convert?payload=720token",
            "ext": "mp4",
            "name": "MP4",
            "quality": "720",
            "isConverterUI": true
          },
          {
            "url": "https://rr5.googlevideo.com/videoplayback?itag=18",
            "ext": "mp4",
            "name": "MP4",
            "quality": "360",
            "qualityNumber": 360,
            "isConverterUI": false,
            "no_audio": false,
            "filesize": 11313282
          }
        ]
      }
      """.trimIndent()
    )

    val parsed = com.example.data.youtube.SsYouTubeDownloadRepository.parseConvertSuccess(
      json = sampleResponse,
      videoId = "Kc_cmgRDTy4",
      fallbackTitle = "Fallback",
      fallbackThumb = null
    )
    assertNotNull(parsed)
    val nonNull = parsed!!
    assertEquals("Sample Video", nonNull.title)
    assertEquals(3, nonNull.formats.size)
    assertEquals("720p MP4", nonNull.formats[0].label)
    assertTrue(nonNull.formats[0].isConverterUI)
    assertEquals("360p MP4", nonNull.formats[1].label)
    org.junit.Assert.assertFalse(nonNull.formats[1].isConverterUI)
    assertEquals("192kbps MP3", nonNull.formats[2].label)
    assertTrue(nonNull.formats[2].isAudio)
  }

  @Test
  fun `secure storage encrypts data files and migrates legacy plaintext cleanly`() {
    val context = org.robolectric.RuntimeEnvironment.getApplication()
    val tmpDir = kotlin.io.path.createTempDirectory("cp_sec_test").toFile()
    try {
      val target = java.io.File(tmpDir, "vault_test.json")
      val originalJson = """{"items":[{"id":"1","title":"Secured"}]}"""
      com.example.security.CricPlaySecureStorage.writeEncryptedFile(
        context = context,
        file = target,
        alias = "vault_test",
        plaintext = originalJson
      )
      val rawOnDisk = target.readText()
      assertTrue(rawOnDisk.startsWith("CPSEC1:"))
      org.junit.Assert.assertFalse(rawOnDisk.contains("Secured"))

      val decrypted = com.example.security.CricPlaySecureStorage.readEncryptedFile(
        context = context,
        file = target,
        alias = "vault_test"
      )
      assertEquals(originalJson, decrypted)

      // Verify legacy plaintext is still readable before re-encryption
      val legacyFile = java.io.File(tmpDir, "legacy.json")
      legacyFile.writeText(originalJson)
      assertEquals(
        originalJson,
        com.example.security.CricPlaySecureStorage.readEncryptedFile(context, legacyFile, "legacy")
      )
    } finally {
      tmpDir.deleteRecursively()
    }
  }

  @Test
  fun `youtube repository parses FEtrending browse json and prioritizes fresh bangladesh trending`() {
    val browseJson = """
      {
        "responseContext": {"visitorData": "CgtBDTestVisitor"},
        "contents": {
          "twoColumnBrowseResultsRenderer": {
            "tabs": [
              {
                "tabRenderer": {
                  "content": {
                    "richGridRenderer": {
                      "contents": [
                        {
                          "richItemRenderer": {
                            "content": {
                              "videoRenderer": {
                                "videoId": "bdTrend0001",
                                "title": {"runs": [{"text": "Dhaka Match Highlights Today"}]},
                                "ownerText": {"runs": [{"text": "Sports BD"}]},
                                "lengthText": {"simpleText": "10:22"},
                                "viewCountText": {"simpleText": "450K views"},
                                "publishedTimeText": {"simpleText": "4 hours ago"},
                                "thumbnail": {"thumbnails": [{"url": "https://i.ytimg.com/vi/bdTrend0001/hq720.jpg", "width": 1280}]}
                              }
                            }
                          }
                        },
                        {
                          "continuationItemRenderer": {
                            "continuationEndpoint": {
                              "continuationCommand": {"token": "NEXT_BD_TOKEN_1"}
                            }
                          }
                        }
                      ]
                    }
                  }
                }
              }
            ]
          }
        }
      }
    """.trimIndent()

    val (parsed, token) = com.example.data.youtube.YouTubeRepository.parseInnerTubeSearchResponse(browseJson)
    assertEquals(1, parsed.size)
    assertEquals("bdTrend0001", parsed[0].id)
    assertEquals("4 hours ago", parsed[0].publishedText)
    assertEquals("NEXT_BD_TOKEN_1", token)

    val staleOfficial = com.example.data.youtube.YtVideoItem(
      id = "old_official",
      title = "Older Popular Clip",
      channel = "Channel A",
      thumb = "",
      durationSec = 180,
      views = 900_000L,
      isLive = false,
      publishedText = "2 weeks ago"
    )
    val freshToday = com.example.data.youtube.YtVideoItem(
      id = "today_viral",
      title = "Today Viral BD Song",
      channel = "Bangla Hits",
      thumb = "",
      durationSec = 240,
      views = 320_000L,
      isLive = false,
      publishedText = "3 hours ago"
    )

    val merged = com.example.data.youtube.YouTubeRepository.mergeBangladeshTrendingAndFresh(
      officialTrending = listOf(staleOfficial, parsed[0]),
      mirrorTrending = emptyList(),
      todayFresh = listOf(freshToday, parsed[0])
    )
    // Fresh today official item leads, deduplicated across sources
    assertEquals(listOf("bdTrend0001", "old_official", "today_viral"), merged.map { it.id })
  }
}
