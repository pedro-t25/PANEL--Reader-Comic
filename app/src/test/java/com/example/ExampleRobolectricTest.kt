package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LibraryViewMode
import com.example.data.local.PreferencesRepository
import com.example.ui.library.LibraryUiState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Panel", appName)
    assertEquals("Cambiar a modo día", context.getString(R.string.switch_to_day_mode))
    assertEquals("Cambiar a modo noche", context.getString(R.string.switch_to_night_mode))
    assertEquals("Vista apilada", context.getString(R.string.view_stacked))
    assertEquals("Carrusel grande", context.getString(R.string.view_carousel))
    assertEquals("Cuadrícula", context.getString(R.string.view_grid))
  }

  @Test
  fun `theme preference defaults to dark and restores synchronously`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val initialRepo = PreferencesRepository(context)
    assertFalse(initialRepo.isLightTheme.value)

    initialRepo.setLightTheme(true)
    assertTrue(initialRepo.isLightTheme.value)

    val coldStartRepo = PreferencesRepository(context)
    assertTrue(coldStartRepo.isLightTheme.value)

    coldStartRepo.setLightTheme(false)
    assertFalse(PreferencesRepository(context).isLightTheme.value)
  }

  @Test
  fun `view mode defaults to stacked and restores synchronously`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val initialRepo = PreferencesRepository(context)
    assertEquals(LibraryViewMode.STACKED, initialRepo.viewMode.value)

    initialRepo.setViewMode(LibraryViewMode.CAROUSEL)
    assertEquals(LibraryViewMode.CAROUSEL, PreferencesRepository(context).viewMode.value)

    initialRepo.setViewMode(LibraryViewMode.GRID)
    assertEquals(LibraryViewMode.GRID, PreferencesRepository(context).viewMode.value)

    initialRepo.setViewMode(LibraryViewMode.STACKED)
    assertEquals(LibraryViewMode.STACKED, PreferencesRepository(context).viewMode.value)
  }

  @Test
  fun `night light defaults to 0 and toggles between 0 and last used value`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = PreferencesRepository(context)
    assertEquals(0, repo.nightLightPercent.value)

    // Toggling from 0 before any drag activates default non-zero value
    val firstToggle = repo.toggleNightLight()
    assertTrue(firstToggle > 0)
    assertEquals(firstToggle, PreferencesRepository(context).nightLightPercent.value)

    // Toggling again turns it off while preserving last used value
    assertEquals(0, repo.toggleNightLight())
    assertEquals(0, PreferencesRepository(context).nightLightPercent.value)

    // Dragging to 75% and committing remembers 75% across cold start
    repo.setNightLightPercent(75, rememberAsLastUsed = true)
    assertEquals(75, PreferencesRepository(context).nightLightPercent.value)

    // Turning off via moon icon and back on restores 75%
    assertEquals(0, repo.toggleNightLight())
    assertEquals(75, PreferencesRepository(context).toggleNightLight())

    // Dragging down to 0% keeps 75% as last used value
    repo.setNightLightPercent(0, rememberAsLastUsed = true)
    assertEquals(0, repo.nightLightPercent.value)
    assertEquals(75, repo.toggleNightLight())
  }

  @Test
  fun `night light spanish strings exist`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Activar luz nocturna", context.getString(R.string.night_light_enable))
    assertEquals("Desactivar luz nocturna", context.getString(R.string.night_light_disable))
    assertEquals("Intensidad de luz nocturna", context.getString(R.string.night_light_slider_cd))
    assertEquals("45%", context.getString(R.string.night_light_percent, 45))
  }

  @Test
  fun `library initial ui state starts loading and spanish loading string exists`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Cargando…", context.getString(R.string.loading_library))
    val initialState = LibraryUiState()
    assertTrue(initialState.isLoading)
    assertTrue(initialState.locations.isEmpty())
    assertFalse(initialState.showFirstFolderHint)
  }

  @Test
  fun `first folder hint flag defaults false and persists once marked shown`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = PreferencesRepository(context)
    assertFalse(repo.firstFolderHintShown.value)

    repo.markFirstFolderHintShown()
    assertTrue(repo.firstFolderHintShown.value)
    assertTrue(PreferencesRepository(context).firstFolderHintShown.value)

    assertEquals(
      "Toca aquí para agregar tu primera carpeta",
      context.getString(R.string.first_folder_hint)
    )
  }
}
