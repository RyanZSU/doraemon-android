package com.doraemon.toolbox.data.diary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OldDiaryBackupTest {

    @Test
    fun `parses the old app backup format`() {
        val json = """
            {
              "version": 1,
              "exportedAt": 1000,
              "entries": [
                {
                  "diaryDate": 500,
                  "content": "第一篇",
                  "createdAt": 450,
                  "updatedAt": 550,
                  "tags": ["家庭", "散步", "家庭"]
                },
                {
                  "title": "旧格式标题被忽略",
                  "content": "没有 diaryDate 的旧记录",
                  "createdAt": 600,
                  "updatedAt": 700
                }
              ]
            }
        """.trimIndent()

        val entries = OldDiaryBackup.parse(json)

        assertEquals(2, entries.size)
        assertEquals(500, entries[0].diaryDate)
        assertEquals(listOf("家庭", "散步"), entries[0].tags)
        assertEquals(600, entries[1].diaryDate) // falls back to createdAt
        assertEquals(listOf<String>(), entries[1].tags)
    }

    @Test
    fun `rejects malformed backup files`() {
        assertThrows(IllegalArgumentException::class.java) {
            OldDiaryBackup.parse("{not json")
        }
    }
}