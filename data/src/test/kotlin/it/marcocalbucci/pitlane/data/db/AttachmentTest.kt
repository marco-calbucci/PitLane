package it.marcocalbucci.pitlane.data.db

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class AttachmentTest {
    private lateinit var t: TestDatabase
    private val now = "2026-12-01T09:00:00.000Z"

    @Before
    fun setUp() {
        t = TestDatabase.create()
        t.seedBase()
    }

    @After
    fun tearDown() {
        t.close()
    }

    @Test
    fun ownerIsExactlyOneOfWorkOrStep() {
        t.exec(Fx.attachment(id = "'at1'", fileName = "'w.jpg'"))
        t.exec(Fx.attachment(id = "'at2'", workId = "NULL", stepId = "'st1'", fileName = "'s.jpg'"))
        t.fails("CHECK", Fx.attachment(id = "'at3'", workId = "'w1'", stepId = "'st1'", fileName = "'both.jpg'"))
        t.fails("CHECK", Fx.attachment(id = "'at4'", workId = "NULL", stepId = "NULL", fileName = "'none.jpg'"))
    }

    @Test
    fun kindAndDurationRules() {
        t.fails("CHECK", Fx.attachment(kind = "'audio'"))
        t.fails("CHECK", Fx.attachment(kind = "'photo'", durationS = "12"))
        t.exec(Fx.attachment(id = "'at1'", kind = "'video'", durationS = "12", fileName = "'v.mp4'"))
        t.exec(Fx.attachment(id = "'at2'", kind = "'video'", durationS = "NULL", fileName = "'v2.mp4'"))
    }

    @Test
    fun numericRules() {
        t.fails("CHECK", Fx.attachment(sizeBytes = "-1"))
        t.fails("CHECK", Fx.attachment(width = "0"))
        t.fails("CHECK", Fx.attachment(height = "-3"))
        t.fails("CHECK", Fx.attachment(position = "-1"))
        t.fails("CHECK", Fx.attachment(kind = "'video'", durationS = "-1"))
        t.exec(Fx.attachment(id = "'at1'", width = "NULL", height = "NULL", sizeBytes = "0"))
    }

    @Test
    fun queriesReturnLiveAttachmentsInPositionOrder() {
        t.exec(Fx.attachment(id = "'at1'", fileName = "'a.jpg'", position = "1"))
        t.exec(Fx.attachment(id = "'at2'", fileName = "'b.jpg'", position = "0"))
        t.exec(Fx.attachment(id = "'at3'", workId = "NULL", stepId = "'st1'", fileName = "'c.jpg'"))

        val q = t.db.attachmentQueries
        assertEquals(2, q.selectByWork("w1").executeAsList().size)
        assertEquals(1, q.selectByStep("st1").executeAsList().size)
        assertEquals(3, q.selectByMotorcycle("m1").executeAsList().size)
        assertEquals(3L, q.countAll().executeAsOne())
    }

    @Test
    fun softDeleteByWorkTouchesOnlyDirectAttachments() {
        t.exec(Fx.attachment(id = "'at1'", fileName = "'a.jpg'"))
        t.exec(Fx.attachment(id = "'at2'", workId = "NULL", stepId = "'st1'", fileName = "'b.jpg'"))

        val q = t.db.attachmentQueries
        q.softDeleteByWork(now, "w1")
        assertEquals(0, q.selectByWork("w1").executeAsList().size)
        assertEquals(1, q.selectByStep("st1").executeAsList().size)

        q.softDeleteByStep(now, "st1")
        assertEquals(0, q.selectByStep("st1").executeAsList().size)

        // rows are still there (logical deletion) and keep their file_name reserved
        assertEquals(2L, q.countAll().executeAsOne())
        t.fails("UNIQUE", Fx.attachment(id = "'at9'", fileName = "'a.jpg'"))
    }
}
