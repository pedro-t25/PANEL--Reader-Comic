package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.BookmarkEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookmarkPersistenceTest {

    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun bookmarks_persistSortedPerFileAndWorkWithoutComicsTableEntry() = runTest {
        val bookmarkDao = db.bookmarkDao()
        val externalUri = "content://external.provider/document/comic_external.cbz"
        val pdfUri = "content://tree/docs/manual.pdf"

        bookmarkDao.insert(BookmarkEntity(comicUri = externalUri, pageIndex = 12))
        bookmarkDao.insert(BookmarkEntity(comicUri = externalUri, pageIndex = 2))
        bookmarkDao.insert(BookmarkEntity(comicUri = externalUri, pageIndex = 7))
        bookmarkDao.insert(BookmarkEntity(comicUri = pdfUri, pageIndex = 4))

        // Returned in ascending page order per file
        assertEquals(listOf(2, 7, 12), bookmarkDao.getBookmarkedPages(externalUri))
        assertEquals(listOf(4), bookmarkDao.observeBookmarkedPages(pdfUri).first())

        // Out-of-bounds bookmarks when file has fewer pages must be safely ignored
        val totalPagesAfterEdit = 8
        val validForFile = bookmarkDao.getBookmarkedPages(externalUri)
            .filter { it in 0 until totalPagesAfterEdit }
        assertEquals(listOf(2, 7), validForFile)

        bookmarkDao.delete(externalUri, 7)
        assertEquals(listOf(2, 12), bookmarkDao.getBookmarkedPages(externalUri))
    }

    @Test
    fun bookmark_spanishStringsMatchSpec() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Página marcada", context.getString(R.string.bookmark_added))
        assertEquals("Marca quitada", context.getString(R.string.bookmark_removed))
        assertEquals("Marcadores", context.getString(R.string.bookmarks_title))
        assertEquals(
            "Aún no hay marcadores. Mantén presionada una página para marcarla.",
            context.getString(R.string.bookmarks_empty)
        )
    }
}
