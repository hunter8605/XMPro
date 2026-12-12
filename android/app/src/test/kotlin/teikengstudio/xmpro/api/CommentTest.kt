package teikengstudio.xmpro.api

import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import teikengstudio.xmpro.model.XmlyException

class CommentTest {
    private val mobileServer = MockWebServer().apply { start() }
    private val webServer = MockWebServer().apply { start() }
    private val clock: () -> Instant = { Instant.parse("2026-11-10T00:00:00Z") }

    private fun client() = XmlyClient(
        http = XmlyHttp(clock = clock, searchOrigin = webServer.url("/").toString().removeSuffix("/")),
        credentials = null,
        clock = clock,
        mobile = mobileServer.url("/").toString().removeSuffix("/"),
        searchOrigin = webServer.url("/").toString().removeSuffix("/"),
    )

    @AfterTest
    fun stop() {
        mobileServer.shutdown()
        webServer.shutdown()
    }

    private fun mobilePayload(
        page: Int = 1,
        totalPages: Int = 2,
        total: Int = 12,
        comments: String = """[
            {"id":11,"uid":7,"nickname":"小王","content":"好听","createAt":"2023-09",
             "smallHeader":"//imagev2.xmcdn.com/a.jpg","likes":3,"replyCount":1,
             "replies":[{"id":12,"nickname":"主播","content":"谢谢","createAt":"2023-10"}]},
            {"id":13,"content":"   ","createAt":"2023-09"},
            {"id":14,"content":"第二行","likes":0}
        ]""",
    ): String = """
        {"ret":0,"msg":"0","comment":{"pageId":$page,"maxPageId":$totalPages,
         "totalCount":$total,"list":$comments}}
    """.trimIndent()

    private fun webPayload(
        page: Int = 1,
        totalPages: Int = 2,
        total: Int = 12,
        comments: String = """[
            {"id":11,"uid":7,"nickname":"小王","content":"好听","createAt":"2023-09",
             "smallHeader":"//imagev2.xmcdn.com/a.jpg","likes":3,"replyCount":1,
             "replies":[{"id":12,"nickname":"主播","content":"谢谢","createAt":"2023-10"}]}
        ]""",
    ): String = """
        {"ret":200,"msg":"success","data":{"currentPage":$page,"totalPage":$totalPages,
         "totalComment":$total,"pageSize":20,"comments":$comments}}
    """.trimIndent()

    @Test
    fun `comments parse from mobile endpoint, empty bodies are dropped and avatars become https`() {
        mobileServer.enqueue(MockResponse().setBody(mobilePayload()))
        val page = client().trackComments("259083794", page = 1)
        assertEquals(2, page.comments.size)
        assertEquals("11", page.comments[0].id)
        assertEquals("好听", page.comments[0].content)
        assertEquals("https://imagev2.xmcdn.com/a.jpg", page.comments[0].avatarUrl)
        assertEquals(3, page.comments[0].likes)
        assertEquals(1, page.comments[0].replies.size)
        assertEquals("谢谢", page.comments[0].replies[0].content)
        // Empty content is a deleted entry and must not reach the UI.
        assertFalse(page.comments.any { it.content.isBlank() })
        assertEquals(12, page.total)
        assertTrue(page.hasMore)
    }

    @Test
    fun `falls back to web comment endpoint when mobile endpoint returns empty`() {
        mobileServer.enqueue(MockResponse().setBody("""{"ret":0,"msg":"0","comment":{"list":[],"totalCount":0}}"""))
        webServer.enqueue(MockResponse().setBody(webPayload(page = 2, totalPages = 2)))
        val page = client().trackComments("259083794", page = 2, pageSize = 30)
        val first = mobileServer.takeRequest()
        val second = webServer.takeRequest()
        assertEquals("/comment-mobile/v1/track/comment?trackId=259083794&pageId=2&pageSize=30", first.path)
        assertEquals("/revision/comment/queryComments?trackId=259083794&page=2&pageSize=30", second.path)
        assertEquals(2, page.page)
        assertFalse(page.hasMore)
    }

    @Test
    fun `a page size above the service limit is clamped`() {
        mobileServer.enqueue(MockResponse().setBody(mobilePayload()))
        client().trackComments("259083794", page = 1, pageSize = 500)
        assertEquals(
            "/comment-mobile/v1/track/comment?trackId=259083794&pageId=1&pageSize=30",
            mobileServer.takeRequest().path,
        )
    }

    @Test
    fun `an invalid track id is rejected before any request`() {
        assertTrue(runCatching { client().trackComments("") }.exceptionOrNull() is XmlyException)
        assertEquals(0, mobileServer.requestCount)
        assertEquals(0, webServer.requestCount)
    }

    @Test
    fun `a missing data object yields an empty page`() {
        mobileServer.enqueue(MockResponse().setBody("""{"ret":0,"msg":"0"}"""))
        webServer.enqueue(MockResponse().setBody("""{"ret":200,"msg":"success"}"""))
        val page = client().trackComments("259083794")
        assertTrue(page.comments.isEmpty())
        assertEquals(0, page.total)
        assertFalse(page.hasMore)
        assertNull(page.comments.firstOrNull())
    }

    @Test
    fun `albumComments parses album comment list and supports hot vs latest order`() {
        val body = """
            {
              "ret": 0,
              "msg": "0",
              "data": {
                "allCommentsCount": 4945,
                "comments": {
                  "pageId": 1,
                  "maxPageId": 248,
                  "totalCount": 4945,
                  "list": [
                    {
                      "commentId": 7835867,
                      "uid": 103273571,
                      "nickname": "听友甲",
                      "content": "全书都很精彩",
                      "likes": 99,
                      "createdAt": 1700000000000,
                      "smallHeader": "//imagev2.xmcdn.com/header.jpg",
                      "replyCount": 1,
                      "replies": [
                        {
                          "replyId": 6039952,
                          "uid": 399697189,
                          "nickname": "听友乙",
                          "content": "同感",
                          "likes": 5,
                          "createdAt": 1700000001000
                        }
                      ]
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        mobileServer.enqueue(MockResponse().setBody(body))
        val page = client().albumComments("291718", page = 1, pageSize = 20, hot = false)
        val req = mobileServer.takeRequest()
        assertTrue(req.path!!.startsWith("/album-comment-mobile/web/album/comment/list/query/"))
        assertTrue(req.path!!.contains("albumId=291718"))
        assertTrue(req.path!!.contains("order=time-desc"))
        assertEquals(4945, page.total)
        assertTrue(page.hasMore)
        assertEquals(1, page.comments.size)
        assertEquals("听友甲", page.comments.first().nickname)
        assertEquals("全书都很精彩", page.comments.first().content)
        assertEquals(1, page.comments.first().replies.size)
        assertEquals("同感", page.comments.first().replies.first().content)
    }
}
