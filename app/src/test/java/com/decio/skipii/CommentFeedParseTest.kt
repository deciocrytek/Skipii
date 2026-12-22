package com.decio.skipii

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Real signed-out comments pages, read for display. */
class CommentFeedParseTest {
    private val page = JSONObject(javaClass.classLoader!!.getResource("comments.json")!!.readText())
    private val gifsPage = JSONObject(javaClass.classLoader!!.getResource("comments_gifs.json")!!.readText())

    @Test fun threadsWithAuthorsAndAvatars() {
        val parsed = CommentFeed.parsePage(page)
        assertEquals(20, parsed.comments.size)
        val first = parsed.comments.first()
        assertEquals("UgxFmxXwREkYrlxxXqN4AaABAg", first.id)
        assertEquals("@elbownio5820", first.author)
        assertEquals("UCAHtFmjxglaQb3TPPanpogw", first.channelId)
        assertTrue(first.avatar!!.startsWith("https://yt3.ggpht.com/"))
        assertTrue(first.text.startsWith("“Well you see thermal conductivity"))
        assertEquals(5400, first.likes)
        assertEquals("6 years ago", first.ago)
        assertEquals(20, first.replyCount)
        assertNotNull(first.repliesToken)
        assertNull(first.gif)
        assertTrue(parsed.comments.all { it.avatar != null && it.author.startsWith("@") })
    }

    @Test fun countAndNextPage() {
        val parsed = CommentFeed.parsePage(page)
        assertEquals(7983, parsed.total)
        assertNotNull(parsed.next)
    }

    @Test fun feedTitleIsTheName() {
        val xml = """<?xml version="1.0"?><feed><id>yt:channel:x</id><title>Tom &amp; Jerry&#39;s</title><author><name>x</name></author>"""
        assertEquals("Tom & Jerry's", ChannelNames.parseTitle(xml))
    }

    @Test fun gifOnlyAndTextPlusGifComments() {
        val parsed = CommentFeed.parsePage(gifsPage)
        assertTrue(parsed.comments.isNotEmpty())

        // Pinned GIF-only comment (blank text, animated WebP on commentSurfaceEntityPayload).
        val gifOnly = parsed.comments.first { it.id == "UgzzCffsdloCeg2ZLVV4AaABAg" }
        assertEquals("", gifOnly.text)
        assertTrue(gifOnly.pinned)
        val g1 = gifOnly.gif
        assertNotNull(g1)
        assertTrue(g1!!.url!!.startsWith("https://i.ytimg.com/c_exp/UgzzCffsdloCeg2ZLVV4AaABAg/"))
        assertEquals(498, g1.width)
        assertEquals(352, g1.height)
        assertEquals(498f / 352f, g1.aspectRatio, 0.01f)
        assertEquals("Comment image attachment", g1.label)

        // Text + GIF comment.
        val textAndGif = parsed.comments.first { it.id == "UgxG7I2Zrdu_ntFhVQV4AaABAg" }
        assertTrue(textAndGif.text.startsWith("To the people who still somehow"))
        val g2 = textAndGif.gif
        assertNotNull(g2)
        assertTrue(g2!!.url!!.startsWith("https://i.ytimg.com/c_exp/UgxG7I2Zrdu_ntFhVQV4AaABAg/"))
        assertEquals(498, g2.width)
        assertEquals(280, g2.height)
        assertEquals(498f / 280f, g2.aspectRatio, 0.01f)

        // Plain text comments on the same page stay without a GIF.
        assertTrue(parsed.comments.any { it.text.isNotBlank() && it.gif == null })
    }

    @Test fun gifReplySourcesAndUnavailableEdgeCases() {
        val synthetic = JSONObject(
            """
            {
              "onResponseReceivedEndpoints": [
                {
                  "appendContinuationItemsAction": {
                    "continuationItems": [
                      {
                        "commentViewModel": {
                          "commentId": "c1.r1",
                          "commentKey": "ck1",
                          "commentSurfaceKey": "sk1"
                        }
                      },
                      {
                        "commentViewModel": {
                          "commentId": "c1.r2",
                          "commentKey": "ck2",
                          "commentSurfaceKey": "sk2"
                        }
                      }
                    ]
                  }
                }
              ],
              "frameworkUpdates": {
                "entityBatchUpdate": {
                  "mutations": [
                    {
                      "entityKey": "ck1",
                      "payload": {
                        "commentEntityPayload": {
                          "properties": { "commentId": "c1.r1", "content": { "content": "" } },
                          "author": { "displayName": "@alice" }
                        }
                      }
                    },
                    {
                      "entityKey": "sk1",
                      "payload": {
                        "commentSurfaceEntityPayload": {
                          "imageAttachmentViewModel": {
                            "commentImageAttachmentViewModel": {
                              "image": {
                                "sources": [
                                  { "url": "//i.ytimg.com/small.webp", "width": 160, "height": 120 },
                                  { "url": "//i.ytimg.com/large.webp", "width": 480, "height": 360 }
                                ]
                              }
                            }
                          }
                        }
                      }
                    },
                    {
                      "entityKey": "ck2",
                      "payload": {
                        "commentEntityPayload": {
                          "properties": { "commentId": "c1.r2", "content": { "content": "" } },
                          "author": { "displayName": "@bob" }
                        }
                      }
                    },
                    {
                      "entityKey": "sk2",
                      "payload": {
                        "commentSurfaceEntityPayload": {
                          "imageAttachmentViewModel": {
                            "commentImageAttachmentViewModel": {
                              "externalImageId": "IM_GONE",
                              "unavailableText": "GIF unavailable"
                            }
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent(),
        )
        val parsed = CommentFeed.parsePage(synthetic)
        assertEquals(2, parsed.comments.size)

        val r1 = parsed.comments[0]
        assertEquals("https://i.ytimg.com/large.webp", r1.gif?.url)
        assertEquals(480, r1.gif?.width)
        assertEquals(360, r1.gif?.height)
        assertEquals(480f / 360f, r1.gif!!.aspectRatio, 0.001f)

        val r2 = parsed.comments[1]
        assertNotNull(r2.gif)
        assertNull(r2.gif?.url)
    }
}
