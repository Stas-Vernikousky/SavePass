package com.example.savepass.data.csv

import com.example.savepass.domain.model.EntryCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** CSV import parsing: header mapping, RFC 4180 quoting, category guess. */
class CsvImportParserTest {

    @Test
    fun `google password manager export without quotes`() {
        val csv = "name,url,username,password\n" +
            "GitHub,https://github.com,alex_dev,s3cret\n" +
            "YouTube,https://youtube.com,user@mail.ru,hunter2\n"
        val result = CsvImportParser.parse(csv)

        assertEquals(2, result.credentials.size)
        assertEquals(0, result.skippedRows)
        val github = result.credentials[0]
        assertEquals("GitHub", github.title)
        assertEquals("https://github.com", github.url)
        assertEquals("alex_dev", github.username)
        assertEquals("s3cret", github.password)
        assertNull(github.notes)
        assertEquals(EntryCategory.DEVELOPMENT, github.category)
    }

    @Test
    fun `bitwarden export with extra columns`() {
        val csv = "folder,favorite,type,name,notes,fields,login_uri,login_username,login_password,login_totp\n" +
            ",,login,Netflix,my notes,,https://netflix.com,alex.k,pass123,\n"
        val result = CsvImportParser.parse(csv)

        assertEquals(1, result.credentials.size)
        val netflix = result.credentials[0]
        assertEquals("Netflix", netflix.title)
        assertEquals("https://netflix.com", netflix.url)
        assertEquals("alex.k", netflix.username)
        assertEquals("pass123", netflix.password)
        assertEquals("my notes", netflix.notes)
    }

    @Test
    fun `quoted fields with commas and escaped quotes`() {
        val csv = "name,url,username,password,notes\n" +
            "\"Doe, John\",https://example.com,john,\"pa,ss\"\"word\",\"line1\nline2\"\n"
        val result = CsvImportParser.parse(csv)

        assertEquals(1, result.credentials.size)
        val row = result.credentials[0]
        assertEquals("Doe, John", row.title)
        assertEquals("pa,ss\"word", row.password)
        assertEquals("line1\nline2", row.notes)
    }

    @Test
    fun `russian headers are recognized`() {
        val csv = "Название,Сайт,Логин,Пароль\n" +
            "Сбербанк,online.sberbank.ru,alex,bank123\n"
        val result = CsvImportParser.parse(csv)

        assertEquals(1, result.credentials.size)
        val row = result.credentials[0]
        assertEquals("Сбербанк", row.title)
        assertEquals("online.sberbank.ru", row.url)
        assertEquals("alex", row.username)
        assertEquals("bank123", row.password)
        assertEquals(EntryCategory.FINANCE, row.category)
    }

    @Test
    fun `headerless file falls back to google column order`() {
        val csv = "GitHub,https://github.com,alex_dev,s3cret\n"
        val result = CsvImportParser.parse(csv)

        assertEquals(1, result.credentials.size)
        assertEquals("GitHub", result.credentials[0].title)
        assertEquals("s3cret", result.credentials[0].password)
    }

    @Test
    fun `rows without title and password are skipped`() {
        // Fully-empty rows are silently dropped as noise; a row that has some
        // data but no usable title/password pair counts as skipped.
        val csv = "name,url,username,password\n" +
            ",,,\n" +
            ",https://example.com,user,\n" +
            "GitHub,,alex_dev,s3cret\n"
        val result = CsvImportParser.parse(csv)

        assertEquals(1, result.credentials.size)
        assertEquals(1, result.skippedRows)
    }

    @Test
    fun `empty content yields no credentials`() {
        val result = CsvImportParser.parse("   \n\r\n")
        assertEquals(0, result.credentials.size)
        assertEquals(0, result.skippedRows)
    }

    @Test
    fun `line breaks inside quoted notes are preserved`() {
        val csv = "name,url,username,password\n" +
            "\"Multi\nline\",https://example.com,u,p\n"
        val result = CsvImportParser.parse(csv)
        assertEquals(1, result.credentials.size)
        assertEquals("Multi\nline", result.credentials[0].title)
    }

    @Test
    fun `category guess by title`() {
        assertEquals(EntryCategory.EMAIL, CsvImportParser.guessCategory("Gmail", null))
        assertEquals(EntryCategory.SOCIAL, CsvImportParser.guessCategory("VK", "https://vk.com"))
        assertEquals(EntryCategory.ENTERTAINMENT, CsvImportParser.guessCategory("Spotify", null))
        assertEquals(EntryCategory.OTHER, CsvImportParser.guessCategory("Что-то своё", null))
    }
}
