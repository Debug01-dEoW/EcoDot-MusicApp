package com.example.ecodot.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartAndCountryCatalogTest {

    @Test
    fun countryCatalogContainsFullRegionSetAndAliases() {
        assertTrue(ChartCountryCatalog.countries.size >= 65)
        assertEquals("ZZ", ChartCountryCatalog.toGlCode("Global"))
        assertEquals("US", ChartCountryCatalog.toGlCode("United States"))
        assertEquals("US", ChartCountryCatalog.toGlCode("US"))
        assertEquals("US", ChartCountryCatalog.toGlCode("usa"))
        assertEquals("GB", ChartCountryCatalog.toGlCode("United Kingdom"))
        assertEquals("GB", ChartCountryCatalog.toGlCode("uk"))
        assertEquals("IN", ChartCountryCatalog.toGlCode("India"))
        assertEquals("JP", ChartCountryCatalog.toGlCode("Japan"))
        assertEquals("KR", ChartCountryCatalog.toGlCode("South Korea"))
        assertEquals("BR", ChartCountryCatalog.toGlCode("Brazil"))
        assertEquals("NG", ChartCountryCatalog.toGlCode("Nigeria"))
        assertEquals("ZW", ChartCountryCatalog.toGlCode("Zimbabwe"))

        assertEquals("🌐", ChartCountryCatalog.resolve("Global").flagEmoji)
        assertEquals("🇺🇸", ChartCountryCatalog.resolve("United States").flagEmoji)
        assertTrue(ChartCountryCatalog.filter("JP").any { it.name == "Japan" })
        assertTrue(ChartCountryCatalog.filter("united").any { it.name == "United States" })
    }

    @Test
    fun getHighResUrlNormalizesSchemesAndGoogleUserContentThumbnails() {
        assertEquals(
            "https://yt3.googleusercontent.com/abc=w1080-h1080-l90-rj",
            YouTubeParser.getHighResUrl("//yt3.googleusercontent.com/abc=w120-h120-l90-rj")
        )
        assertEquals(
            "https://lh3.googleusercontent.com/xyz=w1080-h1080-p-l90-rj",
            YouTubeParser.getHighResUrl("http://lh3.googleusercontent.com/xyz=w60-h60-p-l90-rj")
        )
    }

    @Test
    fun parseChartsRawExtractsTopArtistsVideoChartsGenresAndPodcasts() {
        val sampleJson = """
        {
          "contents": {
            "singleColumnBrowseResultsRenderer": {
              "tabs": [{
                "tabRenderer": {
                  "content": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "musicCarouselShelfRenderer": {
                            "header": {
                              "musicCarouselShelfBasicHeaderRenderer": {
                                "title": { "runs": [{ "text": "Video charts" }] }
                              }
                            },
                            "contents": [{
                              "musicTwoRowItemRenderer": {
                                "title": { "runs": [{ "text": "Trending 20 United States" }] },
                                "subtitle": { "runs": [{ "text": "YouTube Charts" }] },
                                "navigationEndpoint": {
                                  "browseEndpoint": { "browseId": "VLOLAK5uy_test_us" }
                                },
                                "thumbnailRenderer": {
                                  "musicThumbnailRenderer": {
                                    "thumbnail": {
                                      "thumbnails": [{ "url": "https://yt3.googleusercontent.com/chart=s576", "width": 576, "height": 576 }]
                                    }
                                  }
                                }
                              }
                            }]
                          }
                        },
                        {
                          "musicCarouselShelfRenderer": {
                            "header": {
                              "musicCarouselShelfBasicHeaderRenderer": {
                                "title": { "runs": [{ "text": "Top artists" }] }
                              }
                            },
                            "contents": [{
                              "musicResponsiveListItemRenderer": {
                                "flexColumns": [
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Drake" }] } } },
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "29.4M subscribers" }] } } }
                                ],
                                "navigationEndpoint": {
                                  "browseEndpoint": { "browseId": "UCByOQJjav0CUDwxCk-jVNRQ" }
                                },
                                "customIndexColumn": {
                                  "musicCustomIndexColumnRenderer": {
                                    "text": { "runs": [{ "text": "1" }] }
                                  }
                                },
                                "thumbnail": {
                                  "musicThumbnailRenderer": {
                                    "thumbnail": {
                                      "thumbnails": [{ "url": "https://yt3.googleusercontent.com/drake=w120-h120-l90-rj", "width": 120, "height": 120 }]
                                    }
                                  }
                                }
                              }
                            }]
                          }
                        },
                        {
                          "musicCarouselShelfRenderer": {
                            "header": {
                              "musicCarouselShelfBasicHeaderRenderer": {
                                "title": { "runs": [{ "text": "Weekly top podcast shows" }] }
                              }
                            },
                            "contents": [{
                              "musicResponsiveListItemRenderer": {
                                "flexColumns": [
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "The Diary Of A CEO" }] } } },
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Steven Bartlett" }] } } }
                                ],
                                "navigationEndpoint": {
                                  "browseEndpoint": { "browseId": "MPSPPL22egh3ok4cP0T7UZRmP6TMLErZYWMN-l" }
                                },
                                "thumbnail": {
                                  "musicThumbnailRenderer": {
                                    "thumbnail": {
                                      "thumbnails": [{ "url": "https://i.ytimg.com/pl_c/PL22/studio_square_thumbnail.jpg", "width": 544, "height": 544 }]
                                    }
                                  }
                                }
                              }
                            }]
                          }
                        }
                      ]
                    }
                  }
                }
              }]
            }
          }
        }
        """.trimIndent()

        val parsed = YouTubeParser.parseChartsRaw(sampleJson, "United States")
        assertEquals(1, parsed.videoCharts.size)
        assertEquals("Trending 20 United States", parsed.videoCharts.first().title)
        assertEquals(1, parsed.topArtists.size)
        assertEquals("Drake", parsed.topArtists.first().title)
        assertEquals("UCByOQJjav0CUDwxCk-jVNRQ", parsed.topArtists.first().browseId)
        assertEquals("https://yt3.googleusercontent.com/drake=w1080-h1080-l90-rj", parsed.topArtists.first().thumbnailUrl)
        assertEquals(1, parsed.topPodcasts.size)
        assertEquals("The Diary Of A CEO", parsed.topPodcasts.first().title)
    }

    @Test
    fun parseHomeFeedRawParsesTwoColumnSecondaryPlaylistTracks() {
        val playlistJson = """
        {
          "contents": {
            "twoColumnBrowseResultsRenderer": {
              "tabs": [{ "tabRenderer": { "content": { "sectionListRenderer": { "contents": [] } } } }],
              "secondaryContents": {
                "sectionListRenderer": {
                  "contents": [{
                    "musicPlaylistShelfRenderer": {
                      "contents": [{
                        "musicResponsiveListItemRenderer": {
                          "playlistItemData": { "videoId": "kPa7bsKwL-8" },
                          "flexColumns": [
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Die With A Smile" }] } } },
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Lady Gaga & Bruno Mars" }] } } }
                          ],
                          "thumbnail": {
                            "musicThumbnailRenderer": {
                              "thumbnail": {
                                "thumbnails": [{ "url": "https://lh3.googleusercontent.com/smile=w120-h120", "width": 120, "height": 120 }]
                              }
                            }
                          }
                        }
                      }]
                    }
                  }]
                }
              }
            }
          }
        }
        """.trimIndent()

        val feed = YouTubeParser.parseHomeFeedRaw(playlistJson)
        assertTrue(feed.sections.isNotEmpty())
        assertEquals("kPa7bsKwL-8", feed.sections.first().items.first().id)
        assertEquals("Die With A Smile", feed.sections.first().items.first().title)
    }
}
