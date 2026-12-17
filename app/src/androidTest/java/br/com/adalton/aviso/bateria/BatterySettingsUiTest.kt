package br.com.adalton.aviso.bateria

import android.Manifest
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.ScrollView
import android.util.TypedValue
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.swipeLeft
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isChecked
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import androidx.test.platform.app.InstrumentationRegistry
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.hamcrest.Matchers.startsWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BatterySettingsUiTest {
    @get:Rule
    val notificationPermissionRule: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    @Test
    fun mainScreenShowsSettingsAndEachAlertPersistsIndependently() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("aviso_bateria", Context.MODE_PRIVATE).edit().clear().commit()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            onView(withText("Aviso de Bateria")).check(matches(isDisplayed()))
            onView(withText("Conexão do carregador")).check(matches(isDisplayed()))
            onView(withId(R.id.batteryProgress)).check(matches(isDisplayed()))
            onView(withId(R.id.appVersion))
                .check(matches(withText(startsWith("Versão "))))
            onView(withId(R.id.connectedRow))
                .check(matches(isDisplayed()))
            clickRowChild(scenario, R.id.connectedRow, R.id.alertEnabled)
            clickRowChild(scenario, R.id.connectedRow, R.id.increaseButton)
            clickRowChild(scenario, R.id.connectedRow, R.id.testButton)

            scrollIntoView(scenario, R.id.disconnectedRow)
            clickRowChild(scenario, R.id.disconnectedRow, R.id.decreaseButton)
            clickRowChild(scenario, R.id.disconnectedRow, R.id.increaseButton)
            clickRowChild(scenario, R.id.disconnectedRow, R.id.testButton)
            clickRowChild(scenario, R.id.disconnectedRow, R.id.alertEnabled)
            onView(allOf(withId(R.id.alertEnabled), isDescendantOfA(withId(R.id.disconnectedRow))))
                .check(matches(not(isChecked())))

            scrollIntoView(scenario, R.id.lowRow)
            clickRowChild(scenario, R.id.lowRow, R.id.testButton)
            clickRowChild(scenario, R.id.lowRow, R.id.alertEnabled)
            onView(allOf(withId(R.id.alertEnabled), isDescendantOfA(withId(R.id.lowRow))))
                .check(matches(not(isChecked())))

            scrollIntoView(scenario, R.id.fullRow)
            clickRowChild(scenario, R.id.fullRow, R.id.testButton)
            clickRowChild(scenario, R.id.fullRow, R.id.alertEnabled)
            onView(allOf(withId(R.id.alertEnabled), isDescendantOfA(withId(R.id.fullRow))))
                .check(matches(not(isChecked())))

            scrollIntoView(scenario, R.id.checkUpdatesButton)
            onView(withId(R.id.checkUpdatesButton)).check(matches(isDisplayed()))

            scrollIntoView(scenario, R.id.repeatInterval)
            onView(withId(R.id.repeatInterval)).perform(swipeLeft())

            scrollIntoView(scenario, R.id.lowThreshold)
            onView(withId(R.id.lowThreshold)).perform(swipeLeft())

            val settings = AppPreferences(context).load()
            assertEquals(false, settings.connectedEnabled)
            assertEquals(false, settings.disconnectedEnabled)
            assertEquals(false, settings.lowBatteryEnabled)
            assertEquals(false, settings.fullBatteryEnabled)
            assertEquals(3, settings.connectedRepetitions)
            assertEquals(2, settings.disconnectedRepetitions)
            assertNotEquals(5, settings.repeatIntervalSeconds)
            assert(settings.repeatIntervalSeconds in 1..30)
            assert(settings.lowBatteryThreshold in 5..95)

            scrollIntoView(scenario, R.id.monitoringSwitch)
            onView(withId(R.id.monitoringSwitch)).perform(click()).check(matches(not(isChecked())))
            onView(withId(R.id.monitoringSwitch)).perform(click()).check(matches(isChecked()))
            onView(withId(R.id.monitoringSwitch)).check(matches(isChecked()))
            onView(allOf(withId(R.id.alertEnabled), isDescendantOfA(withId(R.id.connectedRow))))
                .check(matches(not(isChecked())))
        } finally {
            scenario.close()
            BatteryMonitorService.stop(context)
            context.getSharedPreferences("aviso_bateria", Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test
    fun installerIntentUsesPrivateFileProviderUriAndAPKType() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val updateDirectory = File(context.filesDir, "updates").apply { mkdirs() }
        val apkFile = File(updateDirectory, "installer-intent-test.apk").apply {
            writeText("test")
        }
        try {
            val intent = ApkUpdateInstaller.createInstallIntent(context, apkFile)

            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals("application/vnd.android.package-archive", intent.type)
            assertEquals("content", intent.data?.scheme)
            assert(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        } finally {
            apkFile.delete()
            updateDirectory.delete()
        }
    }

    @Test
    fun allPalettesApplyImmediatelyAndRemainSelectedAfterActivityRestart() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("aviso_bateria", Context.MODE_PRIVATE).edit().clear().commit()
        AppPreferences(context).save(AppSettings(monitoringEnabled = false))
        val themePreferences = ThemePreferences(context)
        themePreferences.savePalette(AppPalette.GRAPHITE_BLUE)
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            AppPalette.entries.forEach { palette ->
                scrollIntoView(scenario, R.id.appearanceButton)
                onView(withId(R.id.appearanceButton)).perform(click())
                onView(withText(context.getString(palette.titleResource))).perform(click())

                scenario.onActivity { activity ->
                    assertEquals(palette, themePreferences.selectedPalette())
                    val background = TypedValue()
                    assertTrue(
                        activity.theme.resolveAttribute(
                            R.attr.paletteBackground,
                            background,
                            true
                        )
                    )
                    assertEquals(palette.previewColors(activity)[0], background.data)
                }
                onView(withId(R.id.appearanceButton))
                    .check(matches(withText(
                        context.getString(
                            R.string.appearance_select,
                            context.getString(palette.titleResource)
                        )
                    )))
            }

            scenario.recreate()
            assertEquals(AppPalette.LIGHT, themePreferences.selectedPalette())
            listOf(
                R.id.temperatureValue,
                R.id.voltageValue,
                R.id.technologyValue,
                R.id.lastUpdatedValue
            ).forEach { viewId ->
                scrollIntoView(scenario, viewId)
                onView(withId(viewId)).check(matches(isDisplayed()))
            }
        } finally {
            scenario.close()
            themePreferences.savePalette(AppPalette.GRAPHITE_BLUE)
            BatteryMonitorService.stop(context)
        }
    }

    @Test
    fun informationCenterDisplaysPersistedUpdateAndMonitoringState() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        AppPreferences(context).save(AppPreferences(context).load().copy(monitoringEnabled = false))
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            scenario.onActivity {
                UpdatePreferences(context).recordCheck(
                    UpdateCheckWorker.STATUS_NO_RELEASE,
                    nowMillis = 10_000L
                )
            }
            scrollIntoView(scenario, R.id.informationButton)
            onView(withId(R.id.informationButton)).perform(click())
            onView(withId(R.id.infoAppVersion)).check(matches(isDisplayed()))
            onView(withId(R.id.infoMonitoring))
                .check(matches(withText(context.getString(R.string.information_monitoring_off))))
            onView(withId(R.id.infoCheckResult))
                .check(matches(withText(context.getString(R.string.information_check_no_release))))
            onView(withId(R.id.infoHistory))
                .check(matches(withText(containsString(
                    context.getString(R.string.history_no_release)
                ))))
        } finally {
            scenario.close()
            BatteryMonitorService.stop(context)
        }
    }

    private fun clickRowChild(
        scenario: ActivityScenario<MainActivity>,
        rowId: Int,
        childId: Int
    ) {
        scrollIntoView(scenario, rowId)
        onView(allOf(withId(childId), isDescendantOfA(withId(rowId)))).perform(click())
    }

    private fun scrollIntoView(scenario: ActivityScenario<MainActivity>, viewId: Int) {
        scenario.onActivity { activity ->
            val scrollView = activity.findViewById<ScrollView>(R.id.mainScrollView)
            val target = activity.findViewById<View>(viewId)
            val targetLocation = IntArray(2)
            val scrollLocation = IntArray(2)
            target.getLocationOnScreen(targetLocation)
            scrollView.getLocationOnScreen(scrollLocation)
            val targetTop = scrollView.scrollY + targetLocation[1] - scrollLocation[1]
            val maxScroll = scrollView.getChildAt(0).height - scrollView.height
            val desiredScroll = (targetTop - scrollView.height / 3)
                .coerceIn(0, maxScroll.coerceAtLeast(0))
            scrollView.scrollTo(0, desiredScroll)
        }
    }

}
