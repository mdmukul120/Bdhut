package com.example

import com.example.data.model.MatchCategory
import com.example.data.model.SportMatch
import com.example.data.network.M3uParser
import com.example.ui.screens.matchesCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun m3uParserExtractsChannelMetadataAndPipeHeaders() {
    val sample = """
      #EXTM3U
      #EXTINF:-1 tvg-id="tsports" tvg-logo="https://example.com/logo.png" group-title="Sports",T Sports HD
      #EXTVLCOPT:http-user-agent="CricPlayAgent/1.0"
      #EXTVLCOPT:http-referrer=https://example.com
      #EXTVLCOPT:http-origin=https://origin.example.com
      https://example.com/stream.m3u8|User-Agent=PipeAgent/2.0
    """.trimIndent()

    val channels = M3uParser.parse(sample)
    assertEquals(1, channels.size)
    assertEquals("T Sports HD", channels[0].name)
    assertEquals("Sports", channels[0].group)
    assertEquals("https://example.com/stream.m3u8", channels[0].streamUrl)
    assertEquals("PipeAgent/2.0", channels[0].userAgent)
    assertEquals("https://example.com", channels[0].referrer)
    assertEquals("https://origin.example.com", channels[0].origin)
  }

  @Test
  fun m3uParserExtractsExtHttpAndKodiPropHeaders() {
    val sample = """
      #EXTM3U
      #EXTINF:-1 group-title="Bangla",Channel I
      #EXTHTTP:{"User-Agent":"BrowserUA","Referer":"https://tv.example.com/"}
      #KODIPROP:inputstream.adaptive.stream_headers=Origin=https://tv.example.com
      https://cdn.example.com/live/index.m3u8
    """.trimIndent()

    val channels = M3uParser.parse(sample)
    assertEquals(1, channels.size)
    assertEquals("Channel I", channels[0].name)
    assertEquals("Bangla", channels[0].group)
    assertEquals("https://cdn.example.com/live/index.m3u8", channels[0].streamUrl)
    assertEquals("BrowserUA", channels[0].userAgent)
    assertEquals("https://tv.example.com/", channels[0].referrer)
    assertEquals("https://tv.example.com", channels[0].origin)
  }

  @Test
  fun m3uParserExtractsKodiPropDrmMetadata() {
    val sample = """
      #EXTM3U
      #EXTINF:-1 group-title="Cricket",Willow DASH
      #KODIPROP:inputstream.adaptive.license_type=clearkey
      #KODIPROP:inputstream.adaptive.license_key=1234567890abcdef1234567890abcdef:fedcba0987654321fedcba0987654321
      https://cdn.example.com/live/manifest.mpd
    """.trimIndent()

    val channels = M3uParser.parse(sample)
    assertEquals(1, channels.size)
    assertEquals("clearkey", channels[0].drmScheme)
    assertEquals("1234567890abcdef1234567890abcdef:fedcba0987654321fedcba0987654321", channels[0].clearKey)
  }

  @Test
  fun m3uParserIgnoresPlaceholderLicenseKey() {
    val sample = """
      #EXTM3U
      #EXTINF:-1 group-title="Sports",Open HLS
      #KODIPROP:inputstream.adaptive.license_type=clearkey
      #KODIPROP:inputstream.adaptive.license_key=0
      https://cdn.example.com/live/open.m3u8
    """.trimIndent()

    val channels = M3uParser.parse(sample)
    assertEquals(1, channels.size)
    assertEquals(null, channels[0].clearKey)
  }

  @Test
  fun m3uParserDeduplicatesCanonicalUrls() {
    val sample = """
      #EXTM3U
      #EXTINF:-1 group-title="Sports",T Sports
      https://cdn.example.com/live/tsports.m3u8/
      #EXTINF:-1 group-title="Sports",T Sports Mirror
      http://cdn.example.com/live/tsports.m3u8
    """.trimIndent()

    val channels = M3uParser.parse(sample)
    assertEquals(1, channels.size)
  }

  @Test
  fun matchesCategoryComputesTodayTomorrowUpcomingAndEndedCountsAccurately() {
    val nowCal = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 10)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val nowMillis = nowCal.timeInMillis

    val todayFuture = SportMatch(
      id = "today1",
      title = "PAK A vs BAN A",
      tournament = "Series",
      sportType = "Cricket",
      team1 = "Pakistan A",
      team2 = "Bangladesh A",
      team1Logo = null,
      team2Logo = null,
      team1Score = null,
      team2Score = null,
      statusText = "Upcoming",
      timeLabel = "4:00 PM",
      startTimeMillis = nowMillis + 6 * 3_600_000L,
      category = MatchCategory.UPCOMING,
      streams = emptyList()
    )

    val tomorrowMatch = todayFuture.copy(
      id = "tom1",
      startTimeMillis = nowMillis + 30 * 3_600_000L,
      category = MatchCategory.UPCOMING
    )

    val endedMatch = todayFuture.copy(
      id = "end1",
      startTimeMillis = nowMillis - 24 * 3_600_000L,
      category = MatchCategory.UPCOMING
    )

    assertTrue(matchesCategory(todayFuture, MatchCategory.TODAY, nowMillis))
    assertTrue(matchesCategory(todayFuture, MatchCategory.UPCOMING, nowMillis))
    assertFalse(matchesCategory(todayFuture, MatchCategory.ENDED, nowMillis))

    assertTrue(matchesCategory(tomorrowMatch, MatchCategory.TOMORROW, nowMillis))
    assertTrue(matchesCategory(tomorrowMatch, MatchCategory.UPCOMING, nowMillis))
    assertFalse(matchesCategory(tomorrowMatch, MatchCategory.TODAY, nowMillis))

    assertTrue(matchesCategory(endedMatch, MatchCategory.ENDED, nowMillis))
    assertFalse(matchesCategory(endedMatch, MatchCategory.UPCOMING, nowMillis))
  }

  @Test
  fun normalizeHeaderPairsUnwrapsCompoundSonyLivUserAgentHeaders() {
    val malformedUa = "User-Agent=Mozilla/5.0 (Windows NT 10.0; Win64; x64) Firefox/150.0&Referer=https://www.sonyliv.com/&Origin=https://www.sonyliv.com"
    val parsed = com.example.data.repository.MatchesRepository.normalizeHeaderPairs("User-Agent", malformedUa)
    assertEquals(3, parsed.size)
    assertEquals("User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Firefox/150.0", parsed[0])
    assertEquals("Referer" to "https://www.sonyliv.com/", parsed[1])
    assertEquals("Origin" to "https://www.sonyliv.com", parsed[2])
  }

  @Test
  fun matchesCategoryRespectsExplicitApiDayBucketAndStatus() {
    val nowMillis = 1_795_780_383_601L
    val liveToday = SportMatch(
      id = "3449",
      title = "Italia T10",
      tournament = "Italia T10",
      sportType = "Cricket",
      team1 = "Italia T10",
      team2 = "Italia T10",
      team1Logo = null,
      team2Logo = null,
      team1Score = null,
      team2Score = null,
      statusText = "53 মিনিট চলছে",
      timeLabel = "27 Nov, 05:00 pm BDT",
      startTimeMillis = nowMillis - 53 * 60_000L,
      category = MatchCategory.LIVE,
      streams = emptyList(),
      dayBucket = "today",
      dayLabel = "আজকে",
      statusLabel = "LIVE চলছে"
    )
    val tomorrowUtcTodayBdtTomorrow = liveToday.copy(
      id = "3476",
      title = "Groningen vs Willem II",
      statusText = "7 ঘণ্টা 7 মি. পর শুরু",
      timeLabel = "28 Nov, 01:00 am BDT",
      category = MatchCategory.TOMORROW,
      dayBucket = "tomorrow",
      dayLabel = "আগামীকাল",
      statusLabel = "আপকামিং"
    )

    assertTrue(matchesCategory(liveToday, MatchCategory.LIVE, nowMillis))
    assertTrue(matchesCategory(liveToday, MatchCategory.TODAY, nowMillis))
    assertFalse(matchesCategory(liveToday, MatchCategory.UPCOMING, nowMillis))

    assertTrue(matchesCategory(tomorrowUtcTodayBdtTomorrow, MatchCategory.TOMORROW, nowMillis))
    assertTrue(matchesCategory(tomorrowUtcTodayBdtTomorrow, MatchCategory.UPCOMING, nowMillis))
    assertFalse(matchesCategory(tomorrowUtcTodayBdtTomorrow, MatchCategory.TODAY, nowMillis))
  }

  @Test
  fun mergeSportsChannelsCombinesPrimaryAndLiveTvSportsWithoutDuplicates() {
    val primary = listOf(
      com.example.data.model.ChannelItem(
        id = "1",
        name = "T Sports",
        group = "Sports",
        logoUrl = null,
        streamUrl = "https://cdn.example.com/tsports.m3u8"
      )
    )
    val allTv = listOf(
      com.example.data.model.ChannelItem(
        id = "10",
        name = "T Sports HD",
        group = "Sports",
        logoUrl = "https://cdn.example.com/tsports.png",
        streamUrl = "http://cdn.example.com/tsports.m3u8/"
      ),
      com.example.data.model.ChannelItem(
        id = "11",
        name = "Star Sports 1",
        group = "Sports",
        logoUrl = "https://cdn.example.com/star.png",
        streamUrl = "https://cdn.example.com/star1.m3u8"
      ),
      com.example.data.model.ChannelItem(
        id = "12",
        name = "Somoy TV",
        group = "News",
        logoUrl = "https://cdn.example.com/somoy.png",
        streamUrl = "https://cdn.example.com/somoy.m3u8"
      )
    )

    val merged = com.example.data.repository.ChannelsRepository.mergeSportsChannels(primary, allTv)
    assertEquals(2, merged.size)
    assertEquals("T Sports", merged[0].name)
    assertEquals("https://cdn.example.com/tsports.png", merged[0].logoUrl)
    assertEquals("Star Sports 1", merged[1].name)
  }

  @Test
  fun matchesMovieCategoryClassifiesSouthIndianBollywoodHollywoodAndBangla() {
    val south = com.example.data.model.MovieItem(
      id = "m1",
      title = "Pushpa 2 (Hindi Dubbed)",
      originalTitle = null,
      year = "2024",
      posterUrl = null,
      releaseDate = "2024-12-05",
      rating = 8.2,
      onlineRating = 8.4,
      language = "te"
    )
    val bollywood = com.example.data.model.MovieItem(
      id = "m2",
      title = "Jawan",
      originalTitle = "जवान",
      year = "2023",
      posterUrl = null,
      releaseDate = "2023-09-07",
      rating = 7.9,
      onlineRating = 8.0,
      language = "hi"
    )
    val hollywood = com.example.data.model.MovieItem(
      id = "m3",
      title = "Dune: Part Two (Dual Audio)",
      originalTitle = null,
      year = "2024",
      posterUrl = null,
      releaseDate = "2024-03-01",
      rating = 8.6,
      onlineRating = 8.8,
      language = "en"
    )
    val bangla = com.example.data.model.MovieItem(
      id = "m4",
      title = "বরবাদ (Borbaad)",
      originalTitle = null,
      year = "2025",
      posterUrl = null,
      releaseDate = "2025-03-30",
      rating = 8.1,
      onlineRating = 8.1,
      language = "bn"
    )

    assertTrue(com.example.data.repository.matchesMovieCategory(south, com.example.data.model.MovieCategory.SOUTH_INDIAN))
    assertFalse(com.example.data.repository.matchesMovieCategory(south, com.example.data.model.MovieCategory.BOLLYWOOD))

    assertTrue(com.example.data.repository.matchesMovieCategory(bollywood, com.example.data.model.MovieCategory.BOLLYWOOD))
    assertFalse(com.example.data.repository.matchesMovieCategory(bollywood, com.example.data.model.MovieCategory.HOLLYWOOD))

    assertTrue(com.example.data.repository.matchesMovieCategory(hollywood, com.example.data.model.MovieCategory.HOLLYWOOD))
    assertFalse(com.example.data.repository.matchesMovieCategory(hollywood, com.example.data.model.MovieCategory.BANGLA))

    assertTrue(com.example.data.repository.matchesMovieCategory(bangla, com.example.data.model.MovieCategory.BANGLA))
    assertTrue(com.example.data.repository.matchesMovieCategory(bangla, com.example.data.model.MovieCategory.ALL))
  }

  @Test
  fun formatSpeedLabelFormatsStandardAndFractionalSpeeds() {
    assertEquals("1.0", com.example.ui.player.formatSpeedLabel(1.0f))
    assertEquals("2.0", com.example.ui.player.formatSpeedLabel(2.0f))
    assertEquals("0.75", com.example.ui.player.formatSpeedLabel(0.75f))
    assertEquals("1.25", com.example.ui.player.formatSpeedLabel(1.25f))
    assertEquals("1.5", com.example.ui.player.formatSpeedLabel(1.5f))
  }

  @Test
  fun localMediaStoreParsesM3uAndDirectStreamLinks() {
    val m3u = """
      #EXTM3U
      #EXTINF:-1 group-title="Sports",T Sports
      https://cdn.example.com/tsports.m3u8
      #EXTINF:-1 group-title="Bangla",Bangla Vision
      https://cdn.example.com/bv.m3u8
    """.trimIndent()
    val fromM3u = com.example.data.local.LocalMediaStore.parseUserInputToChannels("My M3U", m3u)
    assertEquals(2, fromM3u.size)
    assertEquals("T Sports", fromM3u[0].name)
    assertEquals("Bangla Vision", fromM3u[1].name)

    val direct = com.example.data.local.LocalMediaStore.parseUserInputToChannels(
      "Direct Live",
      "https://cdn.example.com/live/index.m3u8|User-Agent=CustomUA"
    )
    assertEquals(1, direct.size)
    assertEquals("Direct Live", direct[0].name)
    assertEquals("CustomUA", direct[0].userAgent)
  }

  @Test
  fun youtubeRepositoryParsesIdsDurationsAndViews() {
    assertEquals("dQw4w9WgXcQ", com.example.data.youtube.YouTubeRepository.extractVideoId("dQw4w9WgXcQ"))
    assertEquals("dQw4w9WgXcQ", com.example.data.youtube.YouTubeRepository.extractVideoId("https://youtu.be/dQw4w9WgXcQ?si=123"))
    assertEquals("dQw4w9WgXcQ", com.example.data.youtube.YouTubeRepository.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    assertEquals("dQw4w9WgXcQ", com.example.data.youtube.YouTubeRepository.extractVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
    assertEquals(null, com.example.data.youtube.YouTubeRepository.extractVideoId("cricket highlights"))

    assertEquals(185, com.example.data.youtube.YouTubeRepository.parseIsoDuration("PT3M5S"))
    assertEquals(3661, com.example.data.youtube.YouTubeRepository.parseIsoDuration("PT1H1M1S"))
    assertEquals("3:05", com.example.data.youtube.YouTubeRepository.formatDuration(185))
    assertEquals("1:01:01", com.example.data.youtube.YouTubeRepository.formatDuration(3661))
    assertEquals("1.5M views", com.example.data.youtube.YouTubeRepository.formatViewCount(1_500_000L))
    assertEquals("12.5K views", com.example.data.youtube.YouTubeRepository.formatViewCount(12_500L))

    assertEquals(
      "AIzaTestKey123",
      com.example.data.youtube.YouTubeRepository.normalizeApiKey(
        "https://youtubei.googleapis.com/youtubei/v1/player?key=AIzaTestKey123"
      )
    )
    assertEquals(null, com.example.data.youtube.YouTubeRepository.normalizeApiKey("YOUR_YOUTUBE_DATA_API_V3_KEY_2"))
    assertEquals(1428, com.example.data.youtube.YouTubeRepository.parseClockDuration("23:48"))
    assertEquals(9_860_040L, com.example.data.youtube.YouTubeRepository.parseCompactViewCount("9,860,040 views"))
    assertEquals(1_200_000L, com.example.data.youtube.YouTubeRepository.parseCompactViewCount("1.2M views"))
    assertEquals("live", com.example.data.youtube.YouTubeCategory.LIVE.label.lowercase())
    assertEquals(true, com.example.data.youtube.YouTubeCategory.LIVE.liveOnly)
    assertEquals(16, com.example.data.youtube.YouTubeCategory.entries.size)
    assertEquals("All", com.example.data.youtube.YouTubeCategory.ALL.label)
  }

  @Test
  fun youtubeAuthHelpersBuildValidSapisidHashAndDetectBotErrors() {
    val cookie = "PREF=tz=Asia.Dhaka; SAPISID=test_sapi_token; __Secure-3PAPISID=secure_token"
    assertEquals("test_sapi_token", com.example.data.youtube.YouTubeRepository.extractCookieValue(cookie, "SAPISID"))
    assertEquals("secure_token", com.example.data.youtube.YouTubeRepository.extractCookieValue(cookie, "__Secure-3PAPISID"))
    assertEquals(null, com.example.data.youtube.YouTubeRepository.extractCookieValue(cookie, "MISSING"))

    val header = com.example.data.youtube.YouTubeRepository.buildSapisidHashHeader(
      sapisid = "abc123",
      origin = "https://www.youtube.com",
      timestampSec = 1700000000L
    )
    assertTrue(header.startsWith("SAPISIDHASH 1700000000_"))
    assertEquals(63, header.length)
    assertTrue(com.example.data.youtube.YouTubeRepository.isBotVerificationError("Sign in to confirm you're not a bot"))
    assertTrue(com.example.data.youtube.YouTubeRepository.isBotVerificationError("LOGIN_REQUIRED"))
    assertFalse(com.example.data.youtube.YouTubeRepository.isBotVerificationError("Network timeout"))
  }

  @Test
  fun youtubePublicConfigAndCodecHelpersExtractAndRankAccurately() {
    val html = """
      <script>
      ytcfg.set({"INNERTUBE_API_KEY":"AIzaPublicDemoKey_123","STS":20145,"VISITOR_DATA":"CgtsVEVTVF9WSVNJVA=="});
      var ytInitialPlayerResponse = {"videoDetails":{"videoId":"abc","nested":{"ok":true}}};
      </script>
    """.trimIndent()

    val (apiKey, sts, visitor) = com.example.data.youtube.YouTubeRepository.extractPublicConfigFromHtml(html)
    assertEquals("AIzaPublicDemoKey_123", apiKey)
    assertEquals(20145, sts)
    assertEquals("CgtsVEVTVF9WSVNJVA==", visitor)

    val playerJson = com.example.data.youtube.YouTubeRepository.extractJsonObjectAfterMarker(
      html,
      "ytInitialPlayerResponse"
    )
    assertEquals("""{"videoDetails":{"videoId":"abc","nested":{"ok":true}}}""", playerJson)

    assertEquals(0, com.example.data.youtube.YouTubeRepository.codecPriorityScore("""video/mp4; codecs="avc1.640028""""))
    assertEquals(1, com.example.data.youtube.YouTubeRepository.codecPriorityScore("""video/webm; codecs="vp9""""))
    assertEquals(3, com.example.data.youtube.YouTubeRepository.codecPriorityScore("""video/mp4; codecs="av01.0.08M.08""""))
    assertEquals(1080, com.example.data.youtube.YouTubeRepository.parseQualityHeight("1080p60"))
    assertEquals(720, com.example.data.youtube.YouTubeRepository.parseQualityHeight("720p HD"))
  }

  @Test
  fun moviesRepositoryClassifiesSeriesCartoonsAndFiltersRestrictedSections() {
    val repo = com.example.data.repository.MoviesRepository()
    assertTrue(repo.isAdultOrRestrictedSection(25, "Erotic movies"))
    assertTrue(repo.isAdultOrRestrictedSection(99, "Adult 18+"))
    assertFalse(repo.isAdultOrRestrictedSection(15, "Bollywood movies"))

    val serial = com.example.data.model.MovieItem(
      id = "s1",
      title = "Panchayat",
      originalTitle = null,
      year = "2024",
      posterUrl = null,
      releaseDate = "2024",
      rating = 8.9,
      onlineRating = 8.9,
      language = "Hindi",
      category = "Bollywood series",
      type = "serial",
      countries = listOf("India")
    )
    val hollywoodSeries = com.example.data.model.MovieItem(
      id = "s2",
      title = "Severance",
      originalTitle = null,
      year = "2025",
      posterUrl = null,
      releaseDate = "2025",
      rating = 8.7,
      onlineRating = 8.7,
      language = "English",
      category = "Hollywood series",
      type = "serial",
      countries = listOf("USA")
    )
    val cartoon = com.example.data.model.MovieItem(
      id = "c1",
      title = "Inside Out 2",
      originalTitle = null,
      year = "2024",
      posterUrl = null,
      releaseDate = "2024",
      rating = 8.0,
      onlineRating = 8.0,
      genres = listOf("Animation", "Family")
    )

    assertTrue(com.example.data.repository.matchesMovieCategory(serial, com.example.data.model.MovieCategory.SERIALS))
    assertTrue(com.example.data.repository.matchesMovieCategory(serial, com.example.data.model.MovieCategory.BOLLYWOOD_SERIES))
    assertFalse(com.example.data.repository.matchesMovieCategory(serial, com.example.data.model.MovieCategory.HOLLYWOOD_SERIES))

    assertTrue(com.example.data.repository.matchesMovieCategory(hollywoodSeries, com.example.data.model.MovieCategory.SERIALS))
    assertTrue(com.example.data.repository.matchesMovieCategory(hollywoodSeries, com.example.data.model.MovieCategory.HOLLYWOOD_SERIES))

    assertTrue(com.example.data.repository.matchesMovieCategory(cartoon, com.example.data.model.MovieCategory.CARTOONS))
  }

  @Test
  fun scoresRepositoryDetectsSportStatusAndParsesCricketSides() {
    val scoresRepo = com.example.data.repository.ScoresRepository()

    val (t1, s1, active1) = scoresRepo.splitCricketSideAndScore("Pakistan A 216/9 ")
    assertEquals("Pakistan A", t1)
    assertEquals("216/9", s1)
    assertFalse(active1)

    val (t2, s2, active2) = scoresRepo.splitCricketSideAndScore("Sri Lanka A 171/5 *")
    assertEquals("Sri Lanka A", t2)
    assertEquals("171/5 *", s2)
    assertTrue(active2)

    val (t3, s3, active3) = scoresRepo.splitCricketSideAndScore("India 210/4 (20 ov)")
    assertEquals("India", t3)
    assertEquals("210/4 (20 ov)", s3)
    assertFalse(active3)

    assertEquals(
      com.example.data.model.ScoreSportType.CRICKET,
      scoresRepo.detectSport("", null, "ICC World Cup", "184/4", "150/8")
    )
    assertEquals(
      com.example.data.model.ScoreSportType.FOOTBALL,
      scoresRepo.detectSport("", null, "English Premier League", "2", "1")
    )
    assertEquals(
      com.example.data.model.ScoreStatus.LIVE,
      scoresRepo.detectStatus("in_play", "67'", null, "2", "1")
    )
    assertEquals(
      com.example.data.model.ScoreStatus.UPCOMING,
      scoresRepo.detectStatus("ns", "", null, null, null)
    )
    assertEquals(
      com.example.data.model.ScoreStatus.FINISHED,
      scoresRepo.detectStatus("post", "Full Time", null, "2", "1")
    )
    assertEquals(
      com.example.data.model.ScoreSportType.CRICKET,
      scoresRepo.detectSportWithCues("", null, "World Cup", null, null, "Pakistan", "Sri Lanka", hasCricketCues = false)
    )
    assertEquals(
      com.example.data.model.ScoreSportType.CRICKET,
      scoresRepo.detectSportWithCues("", null, "World Cup", null, null, "Australia", "England", hasCricketCues = true)
    )
    assertEquals(
      com.example.data.model.ScoreStatus.UPCOMING,
      scoresRepo.detectStatus("scheduled", "", null, null, null)
    )
    assertTrue(scoresRepo.teamsMatch("Bangladesh", "India", "India", "Bangladesh"))
  }

  @Test
  fun imageResolutionHelpersUpgradeLowResAndHttpUrls() {
    assertEquals(
      "https://c.saavncdn.com/cover_500x500.jpg",
      com.example.data.repository.MusicRepository.upgradeImageUrl("http://c.saavncdn.com/cover_150x150.jpg")
    )
    assertEquals(
      "https://c.saavncdn.com/cover_500x500.jpg",
      com.example.data.repository.MusicRepository.upgradeImageUrl("https://c.saavncdn.com/cover_50x50.jpg")
    )

    val moviesRepo = com.example.data.repository.MoviesRepository()
    assertEquals(
      "https://image.tmdb.org/t/p/w500/poster.jpg",
      moviesRepo.resolvePosterUrl("http://image.tmdb.org/t/p/w185/poster.jpg", tmdbWidth = "w500")
    )
    assertEquals(
      "https://image.tmdb.org/t/p/w780/backdrop.jpg",
      moviesRepo.resolvePosterUrl("/backdrop.jpg", tmdbWidth = "w780")
    )

    assertEquals(
      "https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg",
      com.example.data.youtube.YouTubeRepository.normalizeThumbUrl(
        "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
        "dQw4w9WgXcQ"
      )
    )
    assertEquals(
      "https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg",
      com.example.data.youtube.YouTubeRepository.highResThumbUrl("dQw4w9WgXcQ")
    )
  }

  @Test
  fun playbackEnvironmentDetectsEmulatorsAndResolvesDrmUuids() {
    assertTrue(
      com.example.ui.player.PlaybackEnvironment.isEmulatorFingerprint(
        fingerprint = "google/sdk_gphone64_x86_64/emu64xa:15/AP3A.241005.015/12345:userdebug/dev-keys",
        model = "sdk_gphone64_x86_64",
        manufacturer = "Google",
        brand = "google",
        device = "emu64xa",
        product = "sdk_gphone64_x86_64",
        hardware = "ranchu"
      )
    )
    assertFalse(
      com.example.ui.player.PlaybackEnvironment.isEmulatorFingerprint(
        fingerprint = "google/husky/husky:15/AP3A.241005.015/12345:user/release-keys",
        model = "Pixel 8 Pro",
        manufacturer = "Google",
        brand = "google",
        device = "husky",
        product = "husky",
        hardware = "husky"
      )
    )

    assertEquals(
      null,
      com.example.ui.player.DrmDeviceCapabilities.requiredDrmUuid(null, null, null)
    )
    assertEquals(
      androidx.media3.common.C.CLEARKEY_UUID,
      com.example.ui.player.DrmDeviceCapabilities.requiredDrmUuid(
        drmScheme = "clearkey",
        drmLicenseUrl = null,
        clearKey = "1234:5678"
      )
    )
    assertEquals(
      androidx.media3.common.C.WIDEVINE_UUID,
      com.example.ui.player.DrmDeviceCapabilities.requiredDrmUuid(
        drmScheme = "widevine",
        drmLicenseUrl = "https://license.example.com/wv",
        clearKey = null
      )
    )
  }

  @Test
  fun appVersionTrackerDetectsUpdatesAndFormatsSplashBadge() {
    assertFalse(
      com.example.ui.auth.AppVersionTracker.isFreshUpdate(
        lastSeenCode = -1,
        currentCode = 2,
        lastSeenName = null,
        currentName = "1.1"
      )
    )
    assertTrue(
      com.example.ui.auth.AppVersionTracker.isFreshUpdate(
        lastSeenCode = 1,
        currentCode = 2,
        lastSeenName = "1.0",
        currentName = "1.1"
      )
    )
    assertFalse(
      com.example.ui.auth.AppVersionTracker.isFreshUpdate(
        lastSeenCode = 2,
        currentCode = 2,
        lastSeenName = "1.1",
        currentName = "1.1"
      )
    )
    assertEquals(
      "Updated • v1.1",
      com.example.ui.auth.AppVersionTracker.formatVersionBadge("1.1", isUpdated = true)
    )
    assertEquals(
      "Version 1.1",
      com.example.ui.auth.AppVersionTracker.formatVersionBadge("v1.1", isUpdated = false)
    )
  }

  @Test
  fun liveScoreApiParserExtractsBuildIdResolvesStatusAndLogos() {
    val html = """
      <html><body>
      <script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"initialData":{"Stages":[]}}},"buildId":"AbCdEf123456"}</script>
      </body></html>
    """.trimIndent()
    assertEquals("AbCdEf123456", com.example.data.repository.LiveScoreApiParser.extractBuildIdFromHtml(html))
    val nextJson = com.example.data.repository.LiveScoreApiParser.extractNextDataJsonFromHtml(html)
    assertTrue(nextJson?.contains("\"Stages\":[]") == true)

    assertEquals(
      "https://lsm-static-prod.livescore.com/medium/enet/123.png",
      com.example.data.repository.LiveScoreApiParser.resolveLiveScoreLogoUrl("enet/123.png")
    )
    assertEquals(
      "https://www.livescore.com/assets/team.png",
      com.example.data.repository.LiveScoreApiParser.resolveLiveScoreLogoUrl("/assets/team.png")
    )
    assertEquals(
      com.example.data.model.ScoreStatus.LIVE,
      com.example.data.repository.LiveScoreApiParser.resolveLiveScoreStatus("67'", 1, "2", "1")
    )
    assertEquals(
      com.example.data.model.ScoreStatus.FINISHED,
      com.example.data.repository.LiveScoreApiParser.resolveLiveScoreStatus("FT", 2, "2", "1")
    )
    assertEquals(
      com.example.data.model.ScoreStatus.UPCOMING,
      com.example.data.repository.LiveScoreApiParser.resolveLiveScoreStatus("NS", 0, null, null)
    )
    assertEquals(5, com.example.data.model.ScoreSportType.entries.size)
  }

  @Test
  fun movieLinkBdParserSortsNewestFirstFiltersRestrictedAndMatchesNewCategories() {
    assertTrue(com.example.data.repository.MovieLinkBdParser.isRestrictedSection("18+ Adult"))
    assertTrue(com.example.data.repository.MovieLinkBdParser.isRestrictedSection("Erotic Picks"))
    assertFalse(com.example.data.repository.MovieLinkBdParser.isRestrictedSection("Top 10 Trending"))

    assertEquals(
      "https://movielinkbd-api-nine.vercel.app/api/play?path=%2Fmovie%2Fdhurandhar-2&ui=compact&autoplay=1&accent=%23A3E635&ep=3",
      com.example.data.repository.MovieLinkBdParser.buildPlayUrl("/movie/dhurandhar-2", episode = 3)
    )

    assertEquals(13, com.example.data.model.MovieCategory.entries.size)

    val older = com.example.data.model.MovieItem(
      id = "m_old",
      title = "Classic Hit",
      originalTitle = null,
      year = "2021",
      posterUrl = null,
      releaseDate = "2021-05-10",
      rating = 8.9,
      onlineRating = 8.9,
      timestamp = 1700000000L,
      isNew = false
    )
    val newerYear = older.copy(
      id = "m_year",
      title = "Recent Film",
      year = "2025",
      releaseDate = "2025-11-20",
      rating = 7.2,
      onlineRating = 7.2,
      timestamp = 1700000000L,
      isNew = false
    )
    val newestTs = older.copy(
      id = "m_ts",
      title = "Today Premiere",
      year = "2026",
      releaseDate = "2026-12-06",
      rating = 7.5,
      onlineRating = 7.5,
      timestamp = 1796500000L,
      isNew = true
    )

    val sorted = com.example.data.repository.MovieLinkBdParser.sortMoviesNewestFirst(
      listOf(older, newerYear, newestTs)
    )
    assertEquals(listOf("m_ts", "m_year", "m_old"), sorted.map { it.id })

    val animeItem = com.example.data.model.MovieItem(
      id = "a1",
      title = "Solo Leveling",
      originalTitle = null,
      year = "2025",
      posterUrl = null,
      releaseDate = "2025",
      rating = 8.6,
      onlineRating = 8.6,
      path = "/anime/solo-leveling",
      genres = listOf("Anime", "Action"),
      type = "serial"
    )
    val kdramaItem = com.example.data.model.MovieItem(
      id = "k1",
      title = "Lovely Runner",
      originalTitle = null,
      year = "2024",
      posterUrl = null,
      releaseDate = "2024",
      rating = 8.4,
      onlineRating = 8.4,
      language = "Korean",
      category = "K/J/C Drama",
      genres = listOf("Drama")
    )

    assertTrue(com.example.data.repository.matchesMovieCategory(newestTs, com.example.data.model.MovieCategory.NEW_RELEASES))
    assertTrue(com.example.data.repository.matchesMovieCategory(animeItem, com.example.data.model.MovieCategory.ANIME))
    assertTrue(com.example.data.repository.matchesMovieCategory(kdramaItem, com.example.data.model.MovieCategory.K_DRAMA))
  }

  @Test
  fun streamFormatDetectorClassifiesDisguisedHlsDashHtmlAndProgressiveUrls() {
    assertEquals(
      com.example.ui.player.ProbedStreamKind.HLS,
      com.example.ui.player.StreamFormatDetector.classifyProbe(
        contentType = "image/jpeg",
        bodyPrefix = "#EXTM3U\n#EXT-X-VERSION:7"
      )
    )
    assertEquals(
      com.example.ui.player.ProbedStreamKind.HLS,
      com.example.ui.player.StreamFormatDetector.classifyProbe(
        contentType = "application/vnd.apple.mpegurl",
        bodyPrefix = ""
      )
    )
    assertEquals(
      com.example.ui.player.ProbedStreamKind.DASH,
      com.example.ui.player.StreamFormatDetector.classifyProbe(
        contentType = "application/dash+xml",
        bodyPrefix = "<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\">"
      )
    )
    assertEquals(
      com.example.ui.player.ProbedStreamKind.WEB_HTML,
      com.example.ui.player.StreamFormatDetector.classifyProbe(
        contentType = "text/html; charset=utf-8",
        bodyPrefix = "<!DOCTYPE html><html></html>"
      )
    )
    assertEquals(
      com.example.ui.player.ProbedStreamKind.PROGRESSIVE_OR_UNKNOWN,
      com.example.ui.player.StreamFormatDetector.classifyProbe(
        contentType = "video/mp4",
        bodyPrefix = "\u0000\u0000\u0000\u001cftypiso5"
      )
    )
    assertTrue(
      com.example.ui.player.StreamFormatDetector.isClearlyProgressiveMediaUrl(
        "https://cdn.example.com/movies/film.mp4?token=123"
      )
    )
    assertFalse(
      com.example.ui.player.StreamFormatDetector.isClearlyProgressiveMediaUrl(
        "https://hls.newcdn.autos/m/abc123"
      )
    )
  }

  @Test
  fun browserEngineHelperResolvesUrlsQueriesAdBlockingAndTranslateUrls() {
    assertEquals(10, com.example.ui.browser.SearchEngineOption.entries.size)

    assertEquals(
      "https://openai.com",
      com.example.ui.browser.BrowserEngineHelper.resolveOmniboxInput(
        "openai.com",
        com.example.ui.browser.SearchEngineOption.GOOGLE
      )
    )
    assertEquals(
      "http://localhost:8080/test",
      com.example.ui.browser.BrowserEngineHelper.resolveOmniboxInput(
        "http://localhost:8080/test",
        com.example.ui.browser.SearchEngineOption.GOOGLE
      )
    )
    assertEquals(
      "https://duckduckgo.com/?q=bangladesh+cricket",
      com.example.ui.browser.BrowserEngineHelper.resolveOmniboxInput(
        "bangladesh cricket",
        com.example.ui.browser.SearchEngineOption.DUCKDUCKGO
      )
    )
    assertEquals(
      "https://github.com/search?q=compose+webview",
      com.example.ui.browser.BrowserEngineHelper.resolveOmniboxInput(
        "compose webview",
        com.example.ui.browser.SearchEngineOption.GITHUB
      )
    )

    assertEquals(
      "livescore.com",
      com.example.ui.browser.BrowserEngineHelper.extractDomain("https://www.livescore.com/en/cricket/")
    )
    assertTrue(
      com.example.ui.browser.BrowserEngineHelper.isBlockedAdHost("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js")
    )
    assertFalse(
      com.example.ui.browser.BrowserEngineHelper.isBlockedAdHost("https://www.google.com/search?q=cricplay")
    )
    assertEquals(
      "https://translate.google.com/translate?sl=auto&tl=bn&u=https%3A%2F%2Fexample.com%2Fnews",
      com.example.ui.browser.BrowserEngineHelper.buildGoogleTranslateUrl("https://example.com/news", "bn")
    )
    assertEquals(
      "live cricket",
      com.example.ui.browser.BrowserEngineHelper.extractQueryFromUrlOrEmpty("https://www.google.com/search?q=live+cricket")
    )
  }

  @Test
  fun offlineDownloadManagerPureHelpersWorkOnJvm() {
    assertEquals("0 MB", com.example.data.download.OfflineDownloadManager.formatBytes(0L))
    assertEquals("500 KB", com.example.data.download.OfflineDownloadManager.formatBytes(500 * 1024L))
    assertEquals("125.0 MB", com.example.data.download.OfflineDownloadManager.formatBytes(125 * 1024L * 1024L))
    assertEquals("1.50 GB", com.example.data.download.OfflineDownloadManager.formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))

    assertEquals("4.5 MB/s", com.example.data.download.OfflineDownloadManager.formatSpeed((4.5 * 1024 * 1024).toLong()))
    assertEquals("1m 40s left", com.example.data.download.OfflineDownloadManager.formatEta(200_000_000L, 100_000_000L, 1_000_000L))

    assertEquals("mp3", com.example.data.download.OfflineDownloadManager.normalizeExt("MP3", "https://cdn.example.com/file"))
    assertEquals("m4a", com.example.data.download.OfflineDownloadManager.normalizeExt("", "https://cdn.example.com/song.mp4?token=1"))
    assertEquals("Song_Name_320kbps.m4a", com.example.data.download.OfflineDownloadManager.sanitizeFileName("Song: Name!! (320kbps)", "m4a"))

    assertTrue(com.example.data.download.OfflineDownloadManager.isLocalOfflineUri("file:///storage/emulated/0/song.m4a"))
    assertTrue(com.example.data.download.OfflineDownloadManager.isLocalOfflineUri("/data/user/0/com.example/files/song.mp3"))
    assertFalse(com.example.data.download.OfflineDownloadManager.isLocalOfflineUri("https://aac.saavncdn.com/song.m4a"))

    val sampleItem = com.example.data.model.OfflineDownloadItem(
      id = "dl-101",
      title = "Sample Song",
      subtitle = "Artist • Album",
      posterUrl = "https://img.example.com/song.jpg",
      providerId = "music",
      quality = "320 kbps",
      serverName = "CricPlay Music",
      remoteUrl = "https://aac.saavncdn.com/123/song.mp4",
      localFilePath = "/data/user/0/com.example/files/song.m4a",
      mimeExt = "m4a",
      mediaType = com.example.data.model.DownloadMediaType.MUSIC,
      downloadedBytes = 5_000_000L,
      totalBytes = 10_000_000L,
      status = com.example.data.model.DownloadStatus.PAUSED,
      errorMessage = null,
      createdAtMillis = 1_700_000_000_000L,
      completedAtMillis = null
    )
    assertEquals(50, sampleItem.progressPercent)
  }

  @Test
  fun offlineDownloadManagerParsesContentRangeAndValidatesMusicFiles() {
    assertEquals(1_048_576L, com.example.data.download.OfflineDownloadManager.parseTotalBytesFromContentRange("bytes 0-1023/1048576"))
    assertEquals(-1L, com.example.data.download.OfflineDownloadManager.parseTotalBytesFromContentRange("bytes 0-1023/*"))
    assertEquals(-1L, com.example.data.download.OfflineDownloadManager.parseTotalBytesFromContentRange(null))

    val musicItem = com.example.data.model.OfflineDownloadItem(
      id = "m1",
      title = "Believer",
      subtitle = "Imagine Dragons",
      posterUrl = null,
      providerId = "music",
      quality = "320 kbps",
      serverName = "CricPlay Music",
      remoteUrl = "https://aac.saavncdn.com/123/song_320.mp4",
      localFilePath = "/data/user/0/com.example/files/believer.m4a",
      mimeExt = "m4a",
      mediaType = com.example.data.model.DownloadMediaType.MUSIC,
      downloadedBytes = 100L,
      totalBytes = 100L,
      status = com.example.data.model.DownloadStatus.COMPLETED
    )
    assertTrue(com.example.data.download.OfflineDownloadManager.isPlayableAudioFile(musicItem))
    assertFalse(com.example.data.download.OfflineDownloadManager.isPlayableVideoFile(musicItem))

    val ytVideoItem = musicItem.copy(
      id = "v1",
      title = "Match Highlights",
      providerId = "youtube_video",
      quality = "720p MP4",
      mimeExt = "mp4",
      mediaType = com.example.data.model.DownloadMediaType.VIDEO
    )
    val ytAudioItem = musicItem.copy(
      id = "a1",
      title = "Match Song MP3",
      providerId = "youtube_audio",
      quality = "192kbps MP3",
      mimeExt = "mp3",
      mediaType = com.example.data.model.DownloadMediaType.MUSIC
    )
    assertTrue(com.example.data.download.OfflineDownloadManager.isPlayableVideoFile(ytVideoItem))
    assertFalse(com.example.data.download.OfflineDownloadManager.isPlayableAudioFile(ytVideoItem))
    assertTrue(com.example.data.download.OfflineDownloadManager.isPlayableAudioFile(ytAudioItem))

    assertEquals(
      "m4a",
      com.example.data.download.OfflineDownloadManager.normalizeExt(
        mimeExt = "",
        remoteUrl = "https://aac.saavncdn.com/123/song_320.mp4"
      )
    )
  }

  @Test
  fun mkvClusterIndexerBuildsSeekPointsWithoutCues() {
    val out = java.io.ByteArrayOutputStream()
    // EBML header (0x1A45DFA3) with 4-byte payload
    out.write(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x84.toByte(), 0x42, 0x86.toByte(), 0x81.toByte(), 0x01))

    // Build Info element: TimecodeScale (1_000_000 ns) + Duration (3000.0f ms -> 3_000_000 us)
    val durationFloatBytes = java.nio.ByteBuffer.allocate(4).putFloat(3000.0f).array()
    val infoBody = byteArrayOf(
      0x2A, 0xD7.toByte(), 0xB1.toByte(), 0x83.toByte(), 0x0F, 0x42, 0x40,
      0x44, 0x89.toByte(), 0x84.toByte()
    ) + durationFloatBytes
    val infoElement = byteArrayOf(0x15, 0x49, 0xA9.toByte(), 0x66, (0x80 or infoBody.size).toByte()) + infoBody

    fun buildCluster(timecodeMs: Int): ByteArray {
      val tcHi = ((timecodeMs ushr 8) and 0xFF).toByte()
      val tcLo = (timecodeMs and 0xFF).toByte()
      val clusterBody = byteArrayOf(0xE7.toByte(), 0x82.toByte(), tcHi, tcLo, 0xEC.toByte(), 0x80.toByte())
      return byteArrayOf(0x1F, 0x43, 0xB6.toByte(), 0x75, (0x80 or clusterBody.size).toByte()) + clusterBody
    }

    val segmentBody = infoElement + buildCluster(0) + buildCluster(1000) + buildCluster(2000)
    // Segment (0x18538067) with 2-byte VINT size
    val segSizeHi = (0x40 or ((segmentBody.size ushr 8) and 0x3F)).toByte()
    val segSizeLo = (segmentBody.size and 0xFF).toByte()
    out.write(byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67, segSizeHi, segSizeLo))
    out.write(segmentBody)

    val tempFile = kotlin.io.path.createTempFile("cricplay_test_", ".mkv").toFile()
    try {
      tempFile.writeBytes(out.toByteArray())
      val index = com.example.ui.player.MkvClusterIndexer.buildClusterIndex(tempFile)
      org.junit.Assert.assertNotNull(index)
      val nonNull = index!!
      assertEquals(3, nonNull.positions.size)
      assertEquals(0L, nonNull.timesUs[0])
      assertEquals(1_000_000L, nonNull.timesUs[1])
      assertEquals(2_000_000L, nonNull.timesUs[2])
      assertEquals(3_000_000L, nonNull.durationUs)
      assertTrue(nonNull.positions[0] < nonNull.positions[1])
      assertTrue(nonNull.positions[1] < nonNull.positions[2])
    } finally {
      tempFile.delete()
    }
  }

  @Test
  fun vlcOverlayTimeFormatterProducesCleanLabels() {
    assertEquals("01:05", com.example.ui.player.formatMediaTimeMs(65_000L))
    assertEquals("1:01:01", com.example.ui.player.formatMediaTimeMs(3_661_000L))
  }

  @Test
  fun ssYouTubeDownloadRepositorySignsPayloadsOnJvm() {
    val signedJson = com.example.data.youtube.SsYouTubeDownloadRepository.buildSignedJsonWithParams(
      targetUrl = "https://m.youtube.com/watch?v=Kc_cmgRDTy4&pp=0gcJCaMLAYcqIYzv",
      ts = 1796993976154L,
      bundleTs = 1796891267037L,
      tsc = 0L,
      hashSecret = "8d3f3c03b9d06d8f8a04317ef4ca422bc8cee638ddd69e11dd643a15a4dba972"
    )
    assertTrue(signedJson.contains(""""_s":"7d31c3038d0e4f455407774d765c83571dd7fd8d588b058e3f3efeff206eac42""""))
    assertEquals(""""https://youtu.be/abc"""", com.example.data.youtube.SsYouTubeDownloadRepository.jsQuoteString("https://youtu.be/abc"))
  }

  @Test
  fun endpointVaultDecodesProtectedRepositoryEndpointsAndFreshnessHelperWorks() {
    assertEquals("https://mukullive.ai.studio/api/matches", com.example.security.EndpointVault.matches_api())
    assertEquals("https://mukullive.ai.studio", com.example.security.EndpointVault.matches_origin())
    assertEquals("https://mukul-ott2.ai.studio/playlist/sports-active.m3u", com.example.security.EndpointVault.ch_sports())
    assertEquals("https://music45-api.vercel.app/api", com.example.security.EndpointVault.music_base())
    assertEquals("https://movielinkbd-api-nine.vercel.app", com.example.security.EndpointVault.mlbd_base())
    assertEquals("https://mapi.elochkaigolochla.com/api/v1", com.example.security.EndpointVault.elochka_base())
    assertEquals("https://cockpit.ctgmovies.com/api/v1/worldcup/scores", com.example.security.EndpointVault.cockpit_url())
    assertEquals("https://lsm-static-prod.livescore.com/medium/", com.example.security.EndpointVault.ls_logo_base())
    assertEquals("https://youtubei.googleapis.com/youtubei/v1", com.example.security.EndpointVault.yt_it())
    assertEquals("https://api-wh.ssyoutube.com/api/convert", com.example.security.EndpointVault.ssyt_convert())
    assertTrue(com.example.security.EndpointVault.pipedInstances().size >= 5)
    assertTrue(com.example.security.EndpointVault.invidiousInstances().size >= 5)

    assertTrue(com.example.data.youtube.YouTubeRepository.isFreshPublishedText("3 hours ago"))
    assertTrue(com.example.data.youtube.YouTubeRepository.isFreshPublishedText("25 minutes ago"))
    assertTrue(com.example.data.youtube.YouTubeRepository.isFreshPublishedText("1 day ago"))
    assertTrue(com.example.data.youtube.YouTubeRepository.isFreshPublishedText("2h ago"))
    assertFalse(com.example.data.youtube.YouTubeRepository.isFreshPublishedText("2 years ago"))
    assertFalse(com.example.data.youtube.YouTubeRepository.isFreshPublishedText("4 months ago"))
  }
}
