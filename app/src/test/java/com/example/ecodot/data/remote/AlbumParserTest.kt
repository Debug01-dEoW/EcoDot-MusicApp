package com.example.ecodot.data.remote

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumParserTest {

    @Test
    fun extractAudioPlaylistId_ignoresUnrelatedCarouselOlakIds() {
        val json = JSONObject(
            """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "secondaryContents": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "musicShelfRenderer": {
                            "contents": []
                          }
                        },
                        {
                          "musicCarouselShelfRenderer": {
                            "contents": [
                              {
                                "musicTwoRowItemRenderer": {
                                  "subtitle": { "runs": [ { "text": "OLAK5uy_recommendedAlbumWrongId123" } ] }
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
            """.trimIndent()
        )
        assertNull(AlbumParser.extractAudioPlaylistId(json))
    }

    @Test
    fun extractAudioPlaylistId_readsFromMicroformatAndResponsiveHeaderPlayButton() {
        val microJson = JSONObject(
            """
            {
              "microformat": {
                "microformatDataRenderer": {
                  "urlCanonical": "https://music.youtube.com/playlist?list=OLAK5uy_n3bpxgtQFZYqRZuK393wSRII3UB4D5_ck&feature=share"
                }
              }
            }
            """.trimIndent()
        )
        assertEquals("OLAK5uy_n3bpxgtQFZYqRZuK393wSRII3UB4D5_ck", AlbumParser.extractAudioPlaylistId(microJson))

        val headerBtnJson = JSONObject(
            """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicResponsiveHeaderRenderer": {
                                  "buttons": [
                                    {
                                      "musicPlayButtonRenderer": {
                                        "playNavigationEndpoint": {
                                          "watchPlaylistEndpoint": {
                                            "playlistId": "OLAK5uy_lONzr2WDx7bOXJWJNC1YloDy76sCBUHyw"
                                          }
                                        }
                                      }
                                    }
                                  ]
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
        )
        assertEquals("OLAK5uy_lONzr2WDx7bOXJWJNC1YloDy76sCBUHyw", AlbumParser.extractAudioPlaylistId(headerBtnJson))
    }

    @Test
    fun parseAlbumJsonBundle_parsesTwoColumnResponsiveHeaderEvenWhenMicroformatHasPartialTitle() {
        val step1 = """
            {
              "microformat": {
                "microformatDataRenderer": {
                  "title": "Flower In A Hurricane (feat. Tame Impala, SZA) [From GTAVI]",
                  "urlCanonical": "https://music.youtube.com/playlist?list=OLAK5uy_n3bpxgtQFZYqRZuK393wSRII3UB4D5_ck",
                  "thumbnail": {
                    "thumbnails": [
                      { "url": "https://lh3.googleusercontent.com/cover=w120-h120-l90-rj" }
                    ]
                  }
                }
              },
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicResponsiveHeaderRenderer": {
                                  "title": { "runs": [ { "text": "Flower In A Hurricane" } ] },
                                  "straplineTextOne": {
                                    "runs": [
                                      {
                                        "text": "Justice, Tame Impala, SZA & Grand Theft Auto VI",
                                        "navigationEndpoint": {
                                          "browseEndpoint": { "browseId": "UCcJLC91v0A0iD-CMUWdZkig" }
                                        }
                                      }
                                    ]
                                  },
                                  "subtitle": {
                                    "runs": [
                                      { "text": "Single" },
                                      { "text": " • " },
                                      { "text": "2026" }
                                    ]
                                  },
                                  "secondSubtitle": {
                                    "runs": [
                                      { "text": "1 song" },
                                      { "text": " • " },
                                      { "text": "3 minutes" }
                                    ]
                                  }
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ],
                  "secondaryContents": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "musicShelfRenderer": {
                            "contents": [
                              {
                                "musicResponsiveListItemRenderer": {
                                  "playlistItemData": { "videoId": "JWxoRY7AFSw" },
                                  "flexColumns": [
                                    {
                                      "musicResponsiveListItemFlexColumnRenderer": {
                                        "text": { "runs": [ { "text": "Flower In A Hurricane" } ] }
                                      }
                                    },
                                    {
                                      "musicResponsiveListItemFlexColumnRenderer": {
                                        "text": {
                                          "runs": [
                                            { "text": "Justice", "navigationEndpoint": { "browseEndpoint": { "browseId": "UCcJLC91v0A0iD-CMUWdZkig" } } },
                                            { "text": ", " },
                                            { "text": "Tame Impala" },
                                            { "text": ", " },
                                            { "text": "SZA" }
                                          ]
                                        }
                                      }
                                    }
                                  ],
                                  "fixedColumns": [
                                    {
                                      "musicResponsiveListItemFixedColumnRenderer": {
                                        "text": { "runs": [ { "text": "3:45" } ] }
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        },
                        {
                          "musicCarouselShelfRenderer": {
                            "contents": [
                              {
                                "musicResponsiveListItemRenderer": {
                                  "playlistItemData": { "videoId": "WRONG_CAROUSEL_ID" },
                                  "flexColumns": [
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Recommended Song" } ] } } }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()

        // Simulate empty step2 response: parser must fall back to step1 tracks and NEVER include carousel items
        val emptyStep2 = """{ "contents": {} }"""
        val parsed = AlbumParser.parseAlbumJsonBundle(
            albumId = "MPREb_AoD8dkgVD8o",
            headerJsonStr = step1,
            trackPagesJsonStrs = listOf(emptyStep2)
        )
        assertNotNull(parsed)
        assertEquals("MPREb_AoD8dkgVD8o", parsed!!.albumId)
        assertEquals("Justice, Tame Impala, SZA & Grand Theft Auto VI", parsed.artistName)
        assertEquals("UCcJLC91v0A0iD-CMUWdZkig", parsed.artistId)
        assertEquals("Single", parsed.albumType)
        assertEquals("2026", parsed.year)
        assertEquals(1, parsed.tracks.size)
        assertEquals("JWxoRY7AFSw", parsed.tracks[0].id)
        assertEquals("Justice, Tame Impala, SZA", parsed.tracks[0].artist)
        assertEquals(225_000L, parsed.tracks[0].duration)
        assertEquals("MPREb_AoD8dkgVD8o", parsed.tracks[0].albumId)
        assertEquals("https://www.youtube.com/watch?v=JWxoRY7AFSw", parsed.tracks[0].path)
    }

    @Test
    fun parseAlbumJsonBundle_mergesContinuationPagesAndDeduplicatesByVideoId() {
        val page1 = """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicResponsiveHeaderRenderer": {
                                  "title": { "runs": [ { "text": "GNX" } ] },
                                  "straplineTextOne": {
                                    "runs": [
                                      { "text": "Kendrick Lamar", "navigationEndpoint": { "browseEndpoint": { "browseId": "UCprAFmT0C6O4X0ToEXpeFTQ" } } }
                                    ]
                                  },
                                  "subtitle": { "runs": [ { "text": "Album" }, { "text": " • " }, { "text": "2024" } ] }
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ],
                  "secondaryContents": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "musicPlaylistShelfRenderer": {
                            "contents": [
                              {
                                "musicResponsiveListItemRenderer": {
                                  "playlistItemData": { "videoId": "vid1" },
                                  "flexColumns": [
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "wacced out murals" } ] } } },
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Kendrick Lamar" } ] } } }
                                  ],
                                  "fixedColumns": [
                                    { "musicResponsiveListItemFixedColumnRenderer": { "text": { "runs": [ { "text": "5:18" } ] } } }
                                  ],
                                  "badges": [ { "musicInlineExplicitBadgeRenderer": {} } ]
                                }
                              },
                              {
                                "continuationItemRenderer": {
                                  "continuationEndpoint": {
                                    "continuationCommand": { "token": "TOKEN_PAGE_2" }
                                  }
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val page2 = """
            {
              "onResponseReceivedActions": [
                {
                  "appendContinuationItemsAction": {
                    "continuationItems": [
                      {
                        "musicResponsiveListItemRenderer": {
                          "playlistItemData": { "videoId": "vid1" },
                          "flexColumns": [
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "wacced out murals" } ] } } }
                          ]
                        }
                      },
                      {
                        "musicResponsiveListItemRenderer": {
                          "playlistItemData": { "videoId": "vid2" },
                          "flexColumns": [
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "squabble up" } ] } } },
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Kendrick Lamar" } ] } } }
                          ],
                          "fixedColumns": [
                            { "musicResponsiveListItemFixedColumnRenderer": { "text": { "runs": [ { "text": "2:38" } ] } } }
                          ]
                        }
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        assertEquals(listOf("TOKEN_PAGE_2"), AlbumParser.extractContinuationTokens(JSONObject(page1)))

        val parsed = AlbumParser.parseAlbumJsonBundle(
            albumId = "MPREb_wCND3crJyDP",
            headerJsonStr = page1,
            trackPagesJsonStrs = listOf(page1, page2)
        )
        assertNotNull(parsed)
        assertEquals("GNX", parsed!!.title)
        assertEquals("Kendrick Lamar", parsed.artistName)
        assertEquals("Album", parsed.albumType)
        assertEquals("2024", parsed.year)
        assertEquals(2, parsed.tracks.size)
        assertEquals("vid1", parsed.tracks[0].id)
        assertTrue(parsed.tracks[0].isExplicit)
        assertEquals(318_000L, parsed.tracks[0].duration)
        assertEquals("vid2", parsed.tracks[1].id)
        assertFalse(parsed.tracks[1].isExplicit)
        assertEquals(158_000L, parsed.tracks[1].duration)
    }

    @Test
    fun parseAlbumJsonBundle_parsesAndroidMusicBulletSubtitleAndPath() {
        val amJson = """
            {
              "header": {
                "musicElementHeaderRenderer": {
                  "title": { "runs": [ { "text": "GNX" } ] }
                }
              },
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "itemSectionRenderer": {
                                  "contents": [
                                    {
                                      "elementRenderer": {
                                        "newElement": {
                                          "type": {
                                            "componentType": {
                                              "model": {
                                                "musicListItemWrapperModel": {
                                                  "musicListItemData": {
                                                    "title": "luther",
                                                    "subtitle": "Kendrick Lamar & SZA • 2:58 • 590M plays",
                                                    "onTap": {
                                                      "innertubeCommand": {
                                                        "watchEndpoint": { "videoId": "sNY_2TEmzho" }
                                                      }
                                                    }
                                                  }
                                                }
                                              }
                                            }
                                          }
                                        }
                                      }
                                    }
                                  ]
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

        val parsed = AlbumParser.parseAlbumJsonBundle(
            albumId = "MPREb_wCND3crJyDP",
            headerJsonStr = amJson,
            trackPagesJsonStrs = listOf(amJson)
        )
        assertNotNull(parsed)
        assertEquals(1, parsed!!.tracks.size)
        val t = parsed.tracks[0]
        assertEquals("sNY_2TEmzho", t.id)
        assertEquals("luther", t.title)
        assertEquals("Kendrick Lamar & SZA", t.artist)
        assertEquals(178_000L, t.duration)
        assertEquals("https://www.youtube.com/watch?v=sNY_2TEmzho", t.path)
        assertEquals("MPREb_wCND3crJyDP", t.albumId)
    }

    @Test
    fun helperFunctions_decodeAndNormalizeIdsAndDurations() {
        assertEquals("MPREb_abc", AlbumParser.decodeAlbumId("MPREb_abc"))
        assertEquals("Greatest Hits / Live", AlbumParser.decodeAlbumId("Greatest%20Hits%20%2F%20Live"))
        assertEquals("VLOLAK5uy_test", AlbumParser.toBrowseId("OLAK5uy_test"))
        assertEquals("VLPL1234", AlbumParser.toBrowseId("PL1234"))
        assertEquals("MPREb_123", AlbumParser.toBrowseId("MPREb_123"))
        assertEquals(225_000L, AlbumParser.parseDurationMs("3:45"))
        assertEquals(3_661_000L, AlbumParser.parseDurationMs("1:01:01"))
        assertEquals(0L, AlbumParser.parseDurationMs("2024"))
    }

    @Test
    fun parseAlbumJsonBundle_playlistMarksMusicVideosWithYtVideoSchemeAndKeepsAudioAsHttps() {
        val playlistJson = """
            {
              "header": {
                "musicDetailHeaderRenderer": {
                  "title": { "runs": [ { "text": "Mixed Video Playlist" } ] },
                  "subtitle": { "runs": [ { "text": "Playlist" }, { "text": " • " }, { "text": "2026" } ] }
                }
              },
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicPlaylistShelfRenderer": {
                                  "contents": [
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "vidOmv12345" },
                                        "overlay": {
                                          "musicItemThumbnailOverlayRenderer": {
                                            "content": {
                                              "musicPlayButtonRenderer": {
                                                "playNavigationEndpoint": {
                                                  "watchEndpoint": {
                                                    "videoId": "vidOmv12345",
                                                    "watchEndpointMusicSupportedConfigs": {
                                                      "watchEndpointMusicConfig": {
                                                        "musicVideoType": "MUSIC_VIDEO_TYPE_OMV"
                                                      }
                                                    }
                                                  }
                                                }
                                              }
                                            }
                                          }
                                        },
                                        "thumbnail": {
                                          "musicThumbnailRenderer": {
                                            "thumbnail": {
                                              "thumbnails": [
                                                { "url": "https://i.ytimg.com/vi/vidOmv12345/hqdefault.jpg", "width": 480, "height": 360 }
                                              ]
                                            }
                                          }
                                        },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Epic Song (Official Video)" } ] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Artist A" } ] } } }
                                        ]
                                      }
                                    },
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "audAtv67890" },
                                        "overlay": {
                                          "musicItemThumbnailOverlayRenderer": {
                                            "content": {
                                              "musicPlayButtonRenderer": {
                                                "playNavigationEndpoint": {
                                                  "watchEndpoint": {
                                                    "videoId": "audAtv67890",
                                                    "watchEndpointMusicSupportedConfigs": {
                                                      "watchEndpointMusicConfig": {
                                                        "musicVideoType": "MUSIC_VIDEO_TYPE_ATV"
                                                      }
                                                    }
                                                  }
                                                }
                                              }
                                            }
                                          }
                                        },
                                        "thumbnail": {
                                          "musicThumbnailRenderer": {
                                            "thumbnail": {
                                              "thumbnails": [
                                                { "url": "https://lh3.googleusercontent.com/cover=w120-h120-l90-rj", "width": 120, "height": 120 }
                                              ]
                                            }
                                          }
                                        },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Clean Audio Track" } ] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Artist B" } ] } } }
                                        ]
                                      }
                                    },
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "vidWide9999" },
                                        "thumbnail": {
                                          "musicThumbnailRenderer": {
                                            "thumbnail": {
                                              "thumbnails": [
                                                { "url": "https://i.ytimg.com/vi/vidWide9999/mqdefault.jpg", "width": 320, "height": 180 }
                                              ]
                                            }
                                          }
                                        },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Live Performance" } ] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Artist C" }, { "text": " • " }, { "text": "2.4M views" } ] } } }
                                        ]
                                      }
                                    }
                                  ]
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

        val parsed = AlbumParser.parseAlbumJsonBundle(
            albumId = "VLPLtestMixedVideos",
            headerJsonStr = playlistJson,
            trackPagesJsonStrs = listOf(playlistJson)
        )
        assertNotNull(parsed)
        assertEquals(3, parsed!!.tracks.size)
        assertEquals("ytvideo://vidOmv12345", parsed.tracks[0].path)
        assertEquals("https://www.youtube.com/watch?v=audAtv67890", parsed.tracks[1].path)
        assertEquals("ytvideo://vidWide9999", parsed.tracks[2].path)
        assertTrue(parsed.tracks[0].albumArtUri?.contains("hqdefault") == true || parsed.tracks[0].albumArtUri?.contains("maxresdefault") == true || parsed.tracks[0].albumArtUri?.contains("sddefault") == true)
        assertFalse(AlbumParser.resolveIsPlaylistVideo("MUSIC_VIDEO_TYPE_ATV", "https://i.ytimg.com/vi/x/hqdefault.jpg", 480, 360, null, "official video", true))
        assertFalse(AlbumParser.resolveIsPlaylistVideo(null, "https://i.ytimg.com/vi/x/hqdefault.jpg", 480, 360, null, "song", false))
        assertTrue(AlbumParser.resolveIsPlaylistVideo("MUSIC_VIDEO_TYPE_OMV", null, 0, 0, null, "song", false))
    }
}
