package com.example.ecodot.data.importer

import com.example.ecodot.data.local.entities.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyImportTest {

    @Test
    fun `parseSpotifyUrl extracts playlist album and track IDs across URL formats`() {
        val pl = SpotifyImportParser.parseSpotifyUrl("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc123")
        assertNotNull(pl)
        assertEquals(SpotifyTargetKind.PLAYLIST, pl?.kind)
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", pl?.id)

        val intlAlbum = SpotifyImportParser.parseSpotifyUrl("https://open.spotify.com/intl-fr/album/4aawyAB9vmqN3uQ7FjRGTy")
        assertEquals(SpotifyTargetKind.ALBUM, intlAlbum?.kind)
        assertEquals("4aawyAB9vmqN3uQ7FjRGTy", intlAlbum?.id)

        val uriTrack = SpotifyImportParser.parseSpotifyUrl("spotify:track:1o9mAOmNm3wT2NdyGV1Ard")
        assertEquals(SpotifyTargetKind.TRACK, uriTrack?.kind)
        assertEquals("1o9mAOmNm3wT2NdyGV1Ard", uriTrack?.id)

        assertTrue(SpotifyImportParser.isShortSpotifyLink("https://spotify.link/xyz123"))
    }

    @Test
    fun `parseSpotifyEmbedHtml extracts playlist title artwork and tracks from NEXT_DATA`() {
        val html = """
            <html><head></head><body>
            <script id="__NEXT_DATA__" type="application/json">
            {
              "props": {
                "pageProps": {
                  "state": {
                    "data": {
                      "entity": {
                        "type": "playlist",
                        "name": "Late Night Drive",
                        "subtitle": "Deep",
                        "visualIdentity": {
                          "image": [
                            {"url": "https://img.example/300.jpg", "maxWidth": 300},
                            {"url": "https://img.example/640.jpg", "maxWidth": 640}
                          ]
                        },
                        "trackList": [
                          {"uri": "spotify:track:t1", "title": "Blinding Lights", "subtitle": "The Weeknd", "duration": 200040, "isExplicit": false},
                          {"uri": "spotify:track:t2", "title": "Nightcall", "subtitle": "Kavinsky", "duration": 258000, "isExplicit": false}
                        ]
                      }
                    }
                  }
                }
              }
            }
            </script>
            </body></html>
        """.trimIndent()

        val source = SpotifyImportParser.parseSpotifyEmbedHtml(html)
        assertNotNull(source)
        assertEquals("Late Night Drive", source?.name)
        assertEquals("https://img.example/640.jpg", source?.coverUrl)
        assertEquals(2, source?.tracks?.size)
        assertEquals("Blinding Lights", source?.tracks?.get(0)?.title)
        assertEquals("The Weeknd", source?.tracks?.get(0)?.artist)
        assertEquals(200040L, source?.tracks?.get(0)?.durationMs)
    }

    @Test
    fun `parseImportedFileContent parses Exportify CSV with quoted commas and BOM`() {
        val csv = "\uFEFF" + """
            Track URI,Track Name,Album Name,Artist Name(s),Duration (ms),Explicit
            spotify:track:1,"Hello, World (feat. ""Guest"")",My Album,"Artist One, Artist Two",215000,true
            spotify:track:2,Starboy,Starboy,The Weeknd; Daft Punk,230000,false
        """.trimIndent()

        val collections = SpotifyImportParser.parseImportedFileContent(csv, "Chill_Mix.csv")
        assertEquals(1, collections.size)
        val tracks = collections[0].tracks
        assertEquals(2, tracks.size)
        assertEquals("Hello, World (feat. \"Guest\")", tracks[0].title)
        assertEquals("Artist One, Artist Two", tracks[0].artist)
        assertEquals(215000L, tracks[0].durationMs)
        assertTrue(tracks[0].isExplicit)
        assertEquals("The Weeknd, Daft Punk", tracks[1].artist)
        assertFalse(tracks[1].isExplicit)
    }

    @Test
    fun `parseImportedFileContent parses YourLibrary json as Liked Songs and multi-playlist Playlist1 json`() {
        val yourLibrary = """
            {
              "tracks": [
                {"artist": "Bruno Mars", "album": "24K Magic", "track": "That's What I Like", "uri": "spotify:track:a1"},
                {"artist": "Coldplay", "album": "Parachutes", "track": "Yellow", "uri": "spotify:track:a2"}
              ]
            }
        """.trimIndent()

        val likedRes = SpotifyImportParser.parseImportedFileContent(yourLibrary, "YourLibrary.json")
        assertEquals(1, likedRes.size)
        assertTrue(likedRes[0].isLikedLibrary)
        assertEquals("Spotify Liked Songs", likedRes[0].name)
        assertEquals(2, likedRes[0].tracks.size)

        val playlistExport = """
            {
              "playlists": [
                {
                  "name": "Gym Pump",
                  "items": [
                    {"track": {"trackName": "Till I Collapse", "artistName": "Eminem", "albumName": "The Eminem Show", "trackUri": "spotify:track:e1"}}
                  ]
                },
                {
                  "name": "Study Lo-Fi",
                  "items": [
                    {"track": {"trackName": "Snowfall", "artistName": "Oneheart", "albumName": "Snowfall", "trackUri": "spotify:track:s1"}}
                  ]
                }
              ]
            }
        """.trimIndent()

        val plRes = SpotifyImportParser.parseImportedFileContent(playlistExport, "Playlist1.json")
        assertEquals(2, plRes.size)
        assertEquals("Gym Pump", plRes[0].name)
        assertEquals("Study Lo-Fi", plRes[1].name)
        assertEquals("Till I Collapse", plRes[0].tracks[0].title)
    }

    @Test
    fun `match scorer ranks studio official match above slowed remix and mismatched duration`() {
        val spec = SpotifyTrackSpec(
            title = "Die With A Smile",
            artist = "Lady Gaga, Bruno Mars",
            durationMs = 251_000L
        )
        val slowedRemix = Track(
            id = "yt_slow",
            title = "Die With A Smile (Slowed + Reverb)",
            artist = "Random Channel",
            album = "YouTube Video",
            duration = 310L,
            path = "ytvideo://yt_slow",
            isYouTube = true
        )
        val officialAudio = Track(
            id = "yt_orig",
            title = "Die With A Smile",
            artist = "Lady Gaga & Bruno Mars",
            album = "MAYHEM",
            duration = 251L,
            path = "https://www.youtube.com/watch?v=yt_orig",
            isYouTube = true
        )

        val (ranked, confidence) = SpotifyMatchScorer.rankCandidates(spec, listOf(slowedRemix, officialAudio))
        assertEquals("yt_orig", ranked.first().id)
        assertEquals(MatchConfidence.EXACT, confidence)
    }
}
