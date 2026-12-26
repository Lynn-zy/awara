package me.rerere.awara.ui.component.iwara

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.ui.component.awara.OverlayTestScreen
import me.rerere.awara.ui.component.awara.runOverlayCompose
import me.rerere.awara.ui.component.iwara.param.FilterKeys
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.param.WorkDateFilter
import me.rerere.awara.ui.component.iwara.param.WorkFilterDraft
import me.rerere.awara.ui.component.iwara.param.WorkRatingFilter
import me.rerere.awara.ui.component.iwara.param.toParams
import me.rerere.awara.ui.component.iwara.param.workFilterCount
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class WorkSortAndFilterTest {

    private val fixedToday = LocalDate.of(2026, 4, 15)

    private data class TagEntry(
        val id: String,
        val zh: String,
        val ja: String,
        val en: String,
    )

    private class FakeWorkFilterTagSource(
        private val localEntries: List<TagEntry>,
        private val remoteDisplayEntries: List<TagEntry> = emptyList(),
        private val remoteByQuery: Map<String, WorkTagRemoteResult> = emptyMap(),
        private val remoteHandler: (suspend (String) -> WorkTagRemoteResult)? = null,
    ) : WorkFilterTagSource {
        override fun displayName(tagId: String, locales: LocaleList): String {
            val entry =
                localEntries.firstOrNull { it.id == tagId }
                    ?: remoteDisplayEntries.firstOrNull { it.id == tagId }
                    ?: return tagId
            val lang = if (locales.isEmpty) "zh" else locales[0].language
            return when (lang) {
                "ja" -> entry.ja
                "en" -> entry.en
                else -> entry.zh
            }
        }

        override fun searchLocal(query: String, locales: LocaleList, limit: Int): List<Tag> {
            val needle = query.trim().lowercase()
            if (needle.isEmpty()) return emptyList()
            return localEntries
                .filter { entry ->
                    entry.id.lowercase().contains(needle) ||
                        entry.zh.lowercase().contains(needle) ||
                        entry.ja.lowercase().contains(needle) ||
                        entry.en.lowercase().contains(needle)
                }
                .take(limit)
                .map { Tag(id = it.id, type = "general") }
        }

        override suspend fun searchRemote(query: String): WorkTagRemoteResult =
            remoteHandler?.invoke(query)
                ?: remoteByQuery[query.trim().lowercase()]
                ?: WorkTagRemoteResult.Success(emptyList())
    }

    private fun sampleTagSource(): FakeWorkFilterTagSource =
        FakeWorkFilterTagSource(
            localEntries =
                listOf(
                    TagEntry("hatsune_miku", "初音未来", "初音ミク", "Hatsune Miku"),
                    TagEntry("dance", "舞蹈", "ダンス", "Dance"),
                    TagEntry("genshin_impact", "原神", "原神", "Genshin Impact"),
                    TagEntry("honkai_star_rail", "崩坏：星穹铁道", "崩壊：スターレイル", "Honkai Star Rail"),
                ),
            remoteByQuery =
                mapOf(
                    "miku" to
                        WorkTagRemoteResult.Success(
                            listOf(
                                Tag("hatsune_miku", "character"),
                                Tag("miku_expo", "event"),
                            )
                        )
                ),
        )

    private fun manyTagSource(count: Int = 14): FakeWorkFilterTagSource =
        FakeWorkFilterTagSource(
            localEntries =
                (1..count).map { index ->
                    TagEntry(
                        id = "dance_tag_$index",
                        zh = "舞蹈标签 $index",
                        ja = "ダンスタグ $index",
                        en = "Dance Tag $index",
                    )
                }
        )

    @Composable
    private fun Styled(
        style: AwaraStyle = AwaraStyle.Material3,
        darkTheme: Boolean = false,
        reducedMotion: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        AwaraStyleProvider(
            style = style,
            darkTheme = darkTheme,
            reducedMotion = reducedMotion,
            content = content,
        )
    }

    @Test
    fun workFilterCountAndDraftRoundTripMatchContract() {
        assertEquals(0, workFilterCount(emptyList(), showRating = true))
        assertEquals(
            0,
            workFilterCount(listOf(FilterValue(FilterKeys.RATING, "all")), showRating = true),
        )

        val rawFilters =
            listOf(
                FilterValue(FilterKeys.RATING, "general"),
                FilterValue(FilterKeys.RATING, "ecchi"),
                FilterValue(FilterKeys.DATE, "2024"),
                FilterValue(FilterKeys.DATE, "2025-4"),
                FilterValue(FilterKeys.TAGS, "hatsune_miku"),
                FilterValue(FilterKeys.TAGS, "hatsune_miku"),
                FilterValue(FilterKeys.TAGS, "dance"),
            )
        // 评级 1 + 年月 1 + 去重标签 2 = 4
        assertEquals(4, workFilterCount(rawFilters, showRating = true))
        // 作者主页不计评级：年月 1 + 去重标签 2 = 3
        assertEquals(3, workFilterCount(rawFilters, showRating = false))

        val draft = WorkFilterDraft.fromFilterValues(rawFilters, showRating = true)
        assertEquals(WorkRatingFilter.Ecchi, draft.rating)
        assertEquals(WorkDateFilter(2025, 4), draft.date)
        assertEquals(listOf("hatsune_miku", "dance"), draft.tags)
        assertEquals(
            mapOf(
                FilterKeys.RATING to "ecchi",
                FilterKeys.DATE to "2025-4",
                FilterKeys.TAGS to "hatsune_miku,dance",
            ),
            draft.toFilterValues(showRating = true).toParams(),
        )
        assertEquals(
            mapOf(
                FilterKeys.DATE to "2025-4",
                FilterKeys.TAGS to "hatsune_miku,dance",
            ),
            draft.toFilterValues(showRating = false).toParams(),
        )
    }

    @Test
    fun sortMenuMarksCurrentOptionAndSwitchesBetweenAllFiveWorkSortsInBothStyles() {
        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            var currentSort by mutableStateOf("date")
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            contentAlignment = Alignment.TopStart,
                        ) {
                            WorkSortAndFilterControls(
                                sort = currentSort,
                                onSortChange = { currentSort = it },
                                filterValues = emptyList(),
                                onFiltersApply = {},
                                tagSource = sampleTagSource(),
                            )
                        }
                    }
                }
            ) { screen ->
                val sortTrigger = requireNotNull(screen.findContentDescription("排序：日期"))
                screen.tap(sortTrigger.boundsInRoot.center.x, sortTrigger.boundsInRoot.center.y)

                val expectedLabels = listOf("日期", "趋势", "流行", "播放量", "喜欢")
                expectedLabels.forEach { label ->
                    assertNotNull("$style 排序菜单缺少「$label」", screen.findText(label))
                }
                assertEquals(
                    "$style 当前排序「日期」应标出选中态",
                    true,
                    screen.findText("日期")?.config?.getOrNull(SemanticsProperties.Selected),
                )
                assertNull(
                    "$style 非当前项「喜欢」不应标出选中态",
                    screen.findText("喜欢")?.config?.getOrNull(SemanticsProperties.Selected),
                )

                screen.clickText("喜欢")
                screen.settle()
                assertEquals("$style 点击后应切换到 likes", "likes", currentSort)
                val updatedTrigger = requireNotNull(screen.findContentDescription("排序：喜欢"))

                screen.tap(updatedTrigger.boundsInRoot.center.x, updatedTrigger.boundsInRoot.center.y)
                assertEquals(
                    "$style 再次打开菜单时「喜欢」应为当前选中项",
                    true,
                    screen.findText("喜欢")?.config?.getOrNull(SemanticsProperties.Selected),
                )
            }
        }
    }

    @Test
    fun ratingSectionAppearsOnDiscoverAndHidesOnAuthorProfile() {
        runOverlayCompose(
            content = {
                Styled {
                    WorkFilterSheet(
                        visible = true,
                        initialFilters = emptyList(),
                        showRating = true,
                        onApply = {},
                        onDismissRequest = {},
                        today = fixedToday,
                        tagSource = sampleTagSource(),
                    )
                }
            }
        ) { screen ->
            assertNotNull("发现页应显示评级标题", screen.findText("评级"))
            assertNotNull(screen.findText("全部"))
            assertNotNull(screen.findText("全年龄"))
            assertNotNull(screen.findText("成人"))
        }

        runOverlayCompose(
            content = {
                Styled {
                    WorkFilterSheet(
                        visible = true,
                        initialFilters = listOf(FilterValue(FilterKeys.RATING, "ecchi")),
                        showRating = false,
                        onApply = {},
                        onDismissRequest = {},
                        today = fixedToday,
                        tagSource = sampleTagSource(),
                    )
                }
            }
        ) { screen ->
            assertNull("作者主页不应显示评级标题", screen.findText("评级"))
            assertNull("作者主页不应显示全年龄选项", screen.findText("全年龄"))
            assertNull("作者主页不应显示成人选项", screen.findText("成人"))
        }
    }

    @Test
    fun yearAndMonthToggleFutureMonthsDisabledAndOldSelectedYearScrollsIntoView() {
        var applied: List<FilterValue>? = null
        var visible by mutableStateOf(true)
        runOverlayCompose(
            content = {
                Styled {
                    WorkFilterSheet(
                        visible = visible,
                        initialFilters = emptyList(),
                        showRating = true,
                        onApply = { applied = it },
                        onDismissRequest = { visible = false },
                        today = fixedToday,
                        tagSource = sampleTagSource(),
                    )
                }
            }
        ) { screen ->
            // 未选年份时不展示月份区
            assertNull("未选年份时不应显示月份区", screen.findText("2026 年月份（可选）"))
            assertNull(screen.findText("1 月"))

            // 选中今年 2026 年 -> 展开月份，1..4 月可选、5..12 月禁用
            screen.clickText("2026 年")
            screen.settle()
            assertNotNull(screen.findText("2026 年月份（可选）"))
            val aprilNode = requireNotNull(screen.findText("4 月"))
            val mayNode = requireNotNull(screen.findText("5 月"))
            assertNull("当前月份 4 月应可选", aprilNode.config.getOrNull(SemanticsProperties.Disabled))
            assertNotNull("未来月份 5 月应禁用", mayNode.config.getOrNull(SemanticsProperties.Disabled))

            // 选中 3 月，再点一次 3 月取消月份但保留年份；再点一次 2026 年取消年份并收起月份
            screen.clickText("3 月")
            screen.settle()
            assertEquals(
                ToggleableState.On,
                screen.findText("3 月")?.config?.getOrNull(SemanticsProperties.ToggleableState),
            )
            screen.clickText("3 月")
            screen.settle()
            assertEquals(
                ToggleableState.Off,
                screen.findText("3 月")?.config?.getOrNull(SemanticsProperties.ToggleableState),
            )
            assertNotNull("取消月份后年份仍保留", screen.findText("2026 年月份（可选）"))

            screen.clickText("2026 年")
            screen.settle()
            assertNull("再点一次已选年份后应取消年份并收起月份", screen.findText("2026 年月份（可选）"))

            // 切到 2025 年，12 月可选并能确认提交为 2025-12
            screen.clickText("2025 年")
            screen.settle()
            val decNode = requireNotNull(screen.findText("12 月"))
            assertNull("往年 12 月应可选", decNode.config.getOrNull(SemanticsProperties.Disabled))
            screen.clickText("12 月")
            screen.settle()
            screen.clickText("确认")
            screen.settle()
            assertEquals(listOf(FilterValue(FilterKeys.DATE, "2025-12")), applied)
        }

        // 打开抽屉时已选最旧年份 2014 年，必须自动滚入年份行可见范围内
        runOverlayCompose(
            content = {
                Styled {
                    WorkFilterSheet(
                        visible = true,
                        initialFilters = listOf(FilterValue(FilterKeys.DATE, "2014")),
                        showRating = true,
                        onApply = {},
                        onDismissRequest = {},
                        today = fixedToday,
                        tagSource = sampleTagSource(),
                    )
                }
            }
        ) { screen ->
            val yearRowBounds = requireNotNull(screen.findTag(WORK_FILTER_YEAR_ROW_TEST_TAG)).boundsInRoot
            val year2014 = requireNotNull(screen.findText("2014 年")) { "2014 年应已滚动到可见列表并挂载" }
            assertTrue(
                "2014 年芯片应在年份行可见范围内（chip=${year2014.boundsInRoot}, row=$yearRowBounds）",
                year2014.boundsInRoot.left >= yearRowBounds.left - 2f &&
                    year2014.boundsInRoot.right <= yearRowBounds.right + 2f,
            )
        }
    }

    @Test
    fun monthGridFitsSixColumnsWithoutTextOverflowOn360dpScreenInZhJaAndEn() {
        val cases =
            listOf(
                Triple(
                    Locale.SIMPLIFIED_CHINESE,
                    "2025 年",
                    (1..12).map { "$it 月" },
                ),
                Triple(
                    Locale.JAPANESE,
                    "2025年",
                    (1..12).map { "${it}月" },
                ),
                Triple(
                    Locale.US,
                    "2025",
                    listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"),
                ),
            )
        val density = 2f
        val narrowWidthPx = (360 * density).toInt()
        cases.forEach { (locale, yearLabel, allMonths) ->
            runOverlayCompose(
                screenWidthPx = narrowWidthPx,
                screenHeightPx = 1600,
                content = {
                    val baseContext = LocalContext.current
                    val baseConfig = LocalConfiguration.current
                    val localizedConfig = Configuration(baseConfig).apply { setLocale(locale) }
                    val localizedContext = baseContext.createConfigurationContext(localizedConfig)
                    CompositionLocalProvider(
                        LocalContext provides localizedContext,
                        LocalConfiguration provides localizedConfig,
                        LocalResources provides localizedContext.resources,
                    ) {
                        Styled {
                            WorkFilterSheet(
                                visible = true,
                                initialFilters = listOf(FilterValue(FilterKeys.DATE, "2025")),
                                showRating = false,
                                onApply = {},
                                onDismissRequest = {},
                                today = fixedToday,
                                tagSource = sampleTagSource(),
                            )
                        }
                    }
                },
            ) { screen ->
                assertNotNull(screen.findText(yearLabel))
                allMonths.forEach { monthLabel ->
                    val layout = screen.textLayout(monthLabel)
                    val nodeBounds = requireNotNull(screen.findText(monthLabel)).boundsInRoot
                    assertFalse(
                        "$locale 360dp 窄屏下月份「$monthLabel」被省略截断（textSize=${layout.size}, bounds=$nodeBounds）",
                        layout.isLineEllipsized(0),
                    )
                    assertTrue(
                        "$locale 360dp 窄屏下月份「$monthLabel」文字宽超出格子（textSize=${layout.size}, bounds=$nodeBounds）",
                        layout.size.width <= nodeBounds.width,
                    )
                }
            }
        }
    }

    @Test
    fun tagSearchSupportsZhJaEnMultiSelectPickedAboveInputAndTapToRemove() {
        var applied: List<FilterValue>? = null
        var visible by mutableStateOf(true)
        runOverlayCompose(
            content = {
                Styled {
                    WorkFilterSheet(
                        visible = visible,
                        initialFilters = emptyList(),
                        showRating = false,
                        onApply = { applied = it },
                        onDismissRequest = { visible = false },
                        today = fixedToday,
                        tagSource = sampleTagSource(),
                    )
                }
            }
        ) { screen ->
            assertNotNull("空搜索词时应显示引导文案", screen.findText("输入关键词实时检索标签，点击可连续多选"))

            // 中文检索命中并选中
            screen.setInputText("初音", WORK_FILTER_TAG_INPUT_TEST_TAG)
            assertNotNull(screen.findText("初音未来"))
            screen.clickText("初音未来")
            screen.settle()

            // 日文检索命中（ミク -> 初音未来；ダンス -> 舞蹈）并连续多选第二个标签
            screen.setInputText("ダンス", WORK_FILTER_TAG_INPUT_TEST_TAG)
            assertNotNull(screen.findText("舞蹈"))
            screen.clickText("舞蹈")
            screen.settle()

            // 英文检索命中远端防抖补全并与本地去重合并
            screen.setInputText("miku", WORK_FILTER_TAG_INPUT_TEST_TAG)
            screen.advanceTime(300L)
            assertNotNull("远端防抖补全结果 miku_expo 应合并展示", screen.findText("miku_expo"))

            // 已选标签芯片排在搜索框上面
            val pickedBounds = requireNotNull(screen.findTag(WORK_FILTER_PICKED_TAGS_TEST_TAG)).boundsInRoot
            val inputBounds = requireNotNull(screen.findTag(WORK_FILTER_TAG_INPUT_TEST_TAG)).boundsInRoot
            assertTrue(
                "已选标签应排在搜索框上方（picked=$pickedBounds, input=$inputBounds）",
                pickedBounds.bottom <= inputBounds.top + 2f,
            )

            // 点击已选标签芯片即移除
            val removeMiku = requireNotNull(screen.findContentDescription("移除标签 初音未来"))
            screen.tap(removeMiku.boundsInRoot.center.x, removeMiku.boundsInRoot.center.y)
            assertNull("点选移除后不应再有初音未来已选芯片", screen.findContentDescription("移除标签 初音未来"))
            assertNotNull("其余已选标签舞蹈仍保留", screen.findContentDescription("移除标签 舞蹈"))

            screen.clickText("确认")
            screen.settle()
            assertEquals(listOf(FilterValue(FilterKeys.TAGS, "dance")), applied)
        }
    }

    @Test
    fun confirmAppliesDismissPreservesAndClearOnlyResetsSheetDraft() {
        val initial =
            listOf(
                FilterValue(FilterKeys.RATING, "general"),
                FilterValue(FilterKeys.DATE, "2025-3"),
                FilterValue(FilterKeys.TAGS, "hatsune_miku"),
            )
        var appliedFilters by mutableStateOf(initial)
        var applyCalls by mutableIntStateOf(0)

        runOverlayCompose(
            content = {
                Styled {
                    Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        WorkSortAndFilterControls(
                            sort = "date",
                            onSortChange = {},
                            filterValues = appliedFilters,
                            onFiltersApply = { next ->
                                applyCalls++
                                appliedFilters = next
                            },
                            showRating = true,
                            tagSource = sampleTagSource(),
                        )
                    }
                }
            }
        ) { screen ->
            // 初始角标为 3（评级 1 + 年份 1 + 标签 1）
            val filterTrigger = requireNotNull(screen.findContentDescription("筛选，已选 3 项"))
            screen.tap(filterTrigger.boundsInRoot.center.x, filterTrigger.boundsInRoot.center.y)

            // 修改草稿后直接按返回键关闭 -> 原条件不变
            screen.clickText("成人")
            screen.settle()
            screen.pressBack()
            screen.settle()
            assertEquals("直接关闭不应触发 onApply", 0, applyCalls)
            assertEquals(initial, appliedFilters)
            assertNotNull("徽标数字应仍为 3", screen.findContentDescription("筛选，已选 3 项"))

            // 再次打开 -> 仍是原草稿；点「清空」只清空抽屉内选择，不关闭、不触发 onApply
            val reopen = requireNotNull(screen.findContentDescription("筛选，已选 3 项"))
            screen.tap(reopen.boundsInRoot.center.x, reopen.boundsInRoot.center.y)
            assertNotNull("重开抽屉时原已选标签仍在", screen.findContentDescription("移除标签 初音未来"))

            screen.clickText("清空")
            screen.settle()
            assertEquals("清空只改草稿，不应触发 onApply", 0, applyCalls)
            assertEquals("外部已生效条件尚未改动", initial, appliedFilters)
            assertNotNull("点清空后抽屉应保持打开", screen.findText("确认"))
            assertNull("点清空后抽屉内已选标签应被清除", screen.findContentDescription("移除标签 初音未来"))
            assertNull("点清空后月份区应收起", screen.findText("2025 年月份（可选）"))

            // 再点确认才提交空条件
            screen.clickText("确认")
            screen.settle()
            assertEquals(1, applyCalls)
            assertTrue("确认后已生效条件应为空", appliedFilters.isEmpty())
            assertNotNull("清空确认后徽标归零", screen.findContentDescription("筛选"))
        }
    }

    @Test
    fun keyboardKeepsTagHeaderPickedTagsSearchAndScrollableCandidatesVisibleInBothStyles() {
        val imeHeightPx = 600
        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        WorkFilterSheet(
                            visible = true,
                            initialFilters =
                                listOf(
                                    FilterValue(FilterKeys.RATING, "general"),
                                    FilterValue(FilterKeys.DATE, "2025"),
                                    FilterValue(FilterKeys.TAGS, "dance_tag_1"),
                                ),
                            showRating = true,
                            onApply = {},
                            onDismissRequest = {},
                            today = fixedToday,
                            tagSource = manyTagSource(14),
                        )
                    }
                }
            ) { screen ->
                screen.focusInput("搜索标签")
                screen.showKeyboard(visible = true, heightPx = imeHeightPx)
                screen.setInputText("dance", WORK_FILTER_TAG_INPUT_TEST_TAG)

                val bodyBounds = requireNotNull(screen.findTag(WORK_FILTER_BODY_TEST_TAG)).boundsInRoot
                val titleBounds = requireNotNull(screen.findTag(WORK_FILTER_TAG_TITLE_TEST_TAG)).boundsInRoot
                val pickedBounds = requireNotNull(screen.findTag(WORK_FILTER_PICKED_TAGS_TEST_TAG)).boundsInRoot
                val inputBounds = requireNotNull(screen.findTag(WORK_FILTER_TAG_INPUT_TEST_TAG)).boundsInRoot
                val resultsBounds = requireNotNull(screen.findTag(WORK_FILTER_TAG_RESULTS_TEST_TAG)).boundsInRoot
                val confirmBounds = requireNotNull(screen.findText("确认")).boundsInRoot
                val imeTopPx = OverlayTestScreen.SCREEN_HEIGHT_PX - imeHeightPx

                assertTrue(
                    "$style 确认按钮应贴在软键盘上方（confirm=$confirmBounds, imeTop=$imeTopPx）",
                    confirmBounds.bottom <= imeTopPx + 4f,
                )
                assertTrue(
                    "$style 标签标题必须可见且不滚出抽屉顶部（title=$titleBounds, body=$bodyBounds）",
                    titleBounds.top >= bodyBounds.top - 2f && titleBounds.bottom <= bodyBounds.bottom,
                )
                assertTrue(
                    "$style 已选标签应可见且位于搜索框上方（picked=$pickedBounds, input=$inputBounds）",
                    pickedBounds.top >= titleBounds.bottom - 2f && pickedBounds.bottom <= inputBounds.top + 2f,
                )
                assertTrue(
                    "$style 搜索框应完整可见（input=$inputBounds, body=$bodyBounds）",
                    inputBounds.top >= bodyBounds.top && inputBounds.bottom <= bodyBounds.bottom + 2f,
                )
                assertTrue(
                    "$style 候选列表应在搜索框下方且不超出抽屉内容区（results=$resultsBounds, body=$bodyBounds）",
                    resultsBounds.height > 40f &&
                        resultsBounds.top >= inputBounds.bottom - 2f &&
                        resultsBounds.bottom <= bodyBounds.bottom + 4f,
                )

                // 候选列表应在自身限高容器内独立滚动，且滚动候选时「标签」标题保持不动
                val tag14Before = requireNotNull(screen.findText("舞蹈标签 14")).boundsInRoot
                val tag14HiddenInitially =
                    tag14Before.height <= 0f || tag14Before.bottom > resultsBounds.bottom + 10f
                assertTrue(
                    "$style 14 条候选时末项初始应位于候选可视区之外以便滚入（tag14=$tag14Before, results=$resultsBounds）",
                    tag14HiddenInitially,
                )
                val titleTopBefore = titleBounds.top
                val dragX = resultsBounds.center.x
                repeat(4) {
                    val finger = screen.press(dragX, resultsBounds.bottom - 24f)
                    finger.moveTo(dragX, resultsBounds.top + 24f, steps = 8, stepMillis = 16)
                    finger.lift()
                    screen.settle()
                }
                val tag14After = requireNotNull(screen.findText("舞蹈标签 14")).boundsInRoot
                val titleTopAfter = requireNotNull(screen.findTag(WORK_FILTER_TAG_TITLE_TEST_TAG)).boundsInRoot.top
                assertTrue(
                    "$style 候选区上滑后最后一条应滚入可视范围（after=$tag14After, results=$resultsBounds）",
                    tag14After.height > 20f &&
                        tag14After.top >= resultsBounds.top - 2f &&
                        tag14After.bottom <= resultsBounds.bottom + 4f,
                )
                assertEquals(
                    "$style 滚动候选列表时标签标题不应跟着滑出抽屉",
                    titleTopBefore,
                    titleTopAfter,
                    4f,
                )
            }
        }
    }

    @Test
    fun legacyFilterAndSortAndMediaFilterSheetAreRemoved() {
        val mainSourceRoot = File("src/main/java/me/rerere/awara")
        assertTrue("找不到主源码目录：${mainSourceRoot.absolutePath}", mainSourceRoot.isDirectory)
        val offenders =
            mainSourceRoot
                .walk()
                .filter { it.extension == "kt" }
                .filter { file ->
                    val text = file.readText()
                    "fun FilterAndSort(" in text || "fun MediaFilterSheet(" in text
                }
                .map { it.relativeTo(mainSourceRoot).invariantSeparatorsPath }
                .toList()
        assertEquals("旧的 FilterAndSort 和 MediaFilterSheet 必须彻底删除", emptyList<String>(), offenders)
    }

    @Test
    fun filterBadgeUpdatesWhenSnapshotStateListIsMutatedInPlace() {
        val mutableFilters = mutableStateListOf<FilterValue>()
        runOverlayCompose(
            content = {
                Styled {
                    Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        WorkSortAndFilterControls(
                            sort = "date",
                            onSortChange = {},
                            filterValues = mutableFilters,
                            onFiltersApply = { next ->
                                // 模拟 IndexVM.applyVideoFilters 就地修改同一 SnapshotStateList 实例
                                mutableFilters.clear()
                                mutableFilters.addAll(next)
                            },
                            showRating = true,
                            tagSource = sampleTagSource(),
                        )
                    }
                }
            }
        ) { screen ->
            val initialTrigger = requireNotNull(screen.findContentDescription("筛选"))
            screen.tap(initialTrigger.boundsInRoot.center.x, initialTrigger.boundsInRoot.center.y)

            screen.clickText("全年龄")
            screen.clickText("2025 年")
            screen.setInputText("初音", WORK_FILTER_TAG_INPUT_TEST_TAG)
            screen.clickText("初音未来")
            screen.clickText("确认")
            screen.settle()

            assertNotNull(
                "就地更新 SnapshotStateList 后筛选徽标应立即刷新为 3",
                screen.findContentDescription("筛选，已选 3 项"),
            )

            val updatedTrigger = requireNotNull(screen.findContentDescription("筛选，已选 3 项"))
            screen.tap(updatedTrigger.boundsInRoot.center.x, updatedTrigger.boundsInRoot.center.y)
            screen.clickText("清空")
            screen.clickText("确认")
            screen.settle()

            assertNotNull("清空确认后筛选徽标应立即归零", screen.findContentDescription("筛选"))
        }
    }

    /** 往下一划就能关掉抽屉，选到一半的内容不能丢。 */
    @Test
    fun dismissingKeepsUnconfirmedChoicesForTheSameList() {
        var applied by mutableStateOf(listOf(FilterValue(FilterKeys.TAGS, "genshin_impact")))
        var visible by mutableStateOf(false)
        var target by mutableIntStateOf(0)
        var isOnPage by mutableStateOf(true)
        runOverlayCompose(
            content = {
                val pages = rememberSaveableStateHolder()
                Styled {
                    if (isOnPage) {
                        pages.SaveableStateProvider("发现") {
                            WorkFilterSheet(
                                visible = visible,
                                initialFilters = applied,
                                showRating = true,
                                onApply = { applied = it },
                                onDismissRequest = { visible = false },
                                target = target,
                                today = fixedToday,
                                tagSource = sampleTagSource(),
                            )
                        }
                    }
                }
            }
        ) { screen ->
            fun open() {
                visible = true
                screen.settle()
            }
            fun dismiss() {
                screen.pressBack()
                screen.settle()
                assertFalse(visible)
            }
            fun isPicked(tag: String) = screen.findContentDescription("移除标签 $tag") != null
            fun monthsShown() = screen.findText("2025 年月份（可选）") != null

            open()
            screen.clickText("2025 年")
            screen.setInputText("初音", WORK_FILTER_TAG_INPUT_TEST_TAG)
            screen.clickText("初音未来")
            screen.settle()
            val before = applied
            dismiss()
            assertEquals("没点确认，条件不变", before, applied)

            open()
            assertTrue("年份还选着", monthsShown())
            assertTrue("新选的标签还在", isPicked("初音未来"))
            dismiss()

            isOnPage = false
            screen.settle()
            isOnPage = true
            screen.settle()
            open()
            assertTrue("去别的页面再回来也还在", monthsShown() && isPicked("初音未来"))
            dismiss()

            target = 1
            open()
            assertFalse("视频列表没确认的选择不带到图片列表", monthsShown() || isPicked("初音未来"))
            assertTrue("显示现在生效的条件", isPicked("原神"))
            screen.clickText("清空")
            screen.settle()
            dismiss()
            open()
            assertTrue("清空后没确认就关掉，回到现在生效的条件", isPicked("原神"))
            screen.clickText("2025 年")
            screen.clickText("确认")
            screen.settle()
            applied = emptyList()
            open()
            assertFalse("外面的条件变了，从新条件开始", monthsShown() || isPicked("原神"))
        }
    }

    @Test
    fun expandingMonthWhileKeyboardOpenDoesNotSnapBackToTagSection() {
        runOverlayCompose(
            content = {
                Styled {
                    WorkFilterSheet(
                        visible = true,
                        initialFilters = emptyList(),
                        showRating = true,
                        onApply = {},
                        onDismissRequest = {},
                        today = fixedToday,
                        tagSource = sampleTagSource(),
                    )
                }
            }
        ) { screen ->
            screen.focusInput("搜索标签")
            screen.showKeyboard(visible = true, heightPx = 560)

            // 键盘开着时向上滚回顶部并选择年份展开月份
            val bodyBounds = requireNotNull(screen.findTag(WORK_FILTER_BODY_TEST_TAG)).boundsInRoot
            repeat(3) {
                val finger = screen.press(bodyBounds.center.x, bodyBounds.top + 40f)
                finger.moveTo(bodyBounds.center.x, bodyBounds.bottom - 40f, steps = 8, stepMillis = 16)
                finger.lift()
                screen.settle()
            }
            screen.clickText("2025 年")
            screen.settle()

            val monthTitle = requireNotNull(screen.findText("2025 年月份（可选）")).boundsInRoot
            assertTrue(
                "展开月份后不应被强行拽回底部标签区（monthTitle=$monthTitle, body=$bodyBounds）",
                monthTitle.height > 0f &&
                    monthTitle.top >= bodyBounds.top - 2f &&
                    monthTitle.bottom <= bodyBounds.bottom + 2f,
            )
        }
    }

    /** 打字时候选忽多忽少，搜索框不能跟着跳。 */
    @Test
    fun theSearchBoxStaysPutWhileTyping() = onTagSearch { style, screen ->
        val resting = screen.searchBoxTop()
        for (query in listOf("dance", "dance_tag_1", "dance_tag_14", "没有这个标签", "dance", "")) {
            screen.setInputText(query, WORK_FILTER_TAG_INPUT_TEST_TAG)
            screen.advanceTime(400L)
            assertEquals("$style 搜「$query」时搜索框的位置", resting, screen.searchBoxTop(), 1f)
        }
    }

    /** 已选标签增减一行时，每一帧都不能露出上面的年份，候选也不能盖住按钮。 */
    @Test
    fun wrappingPickedTagsNeverShowsTheSheetMidLayout() = onTagSearch { style, screen ->
        fun top(tag: String) = requireNotNull(screen.findTag(tag)).boundsInRoot.top
        fun bottom(tag: String) = requireNotNull(screen.findTag(tag)).boundsInRoot.bottom
        screen.setInputText("dance", WORK_FILTER_TAG_INPUT_TEST_TAG)
        val titleTop = top(WORK_FILTER_TAG_TITLE_TEST_TAG)
        val resultsBottom = bottom(WORK_FILTER_TAG_RESULTS_TEST_TAG)
        fun tapAndWatch(what: String, x: Float, y: Float) {
            screen.press(x, y).lift()
            repeat(30) { frame ->
                assertEquals("$style $what 第 $frame 帧标题", titleTop, top(WORK_FILTER_TAG_TITLE_TEST_TAG), 1f)
                assertEquals("$style $what 第 $frame 帧候选底边", resultsBottom, bottom(WORK_FILTER_TAG_RESULTS_TEST_TAG), 1f)
                screen.frames(1)
            }
        }
        val rows = mutableSetOf<Float>()
        for (index in 1..4) {
            val row = requireNotNull(screen.findText("舞蹈标签 $index")).boundsInRoot
            tapAndWatch("选第 $index 个", row.center.x, row.center.y)
            rows += screen.searchBoxTop()
        }
        assertTrue("$style 选到换行了 $rows", rows.size > 1)
        for (index in 4 downTo 1) {
            val chip =
                requireNotNull(screen.findContentDescription("移除标签 舞蹈标签 $index")).boundsInRoot
            tapAndWatch("删第 $index 个", chip.center.x, chip.center.y)
        }
    }

    private fun OverlayTestScreen.searchBoxTop() =
        requireNotNull(findTag(WORK_FILTER_TAG_INPUT_TEST_TAG)).boundsInRoot.top

    /** 两种风格各开一次抽屉，点进标签搜索框并弹出键盘。 */
    private fun onTagSearch(block: (AwaraStyle, OverlayTestScreen) -> Unit) {
        for (style in AwaraStyle.entries) {
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        WorkFilterSheet(
                            visible = true,
                            initialFilters = emptyList(),
                            showRating = true,
                            onApply = {},
                            onDismissRequest = {},
                            today = fixedToday,
                            tagSource = manyTagSource(14),
                        )
                    }
                }
            ) { screen ->
                screen.focusInput("搜索标签")
                screen.showKeyboard(visible = true, heightPx = 560)
                block(style, screen)
            }
        }
    }

    @Test
    fun keyboardMultiSelectRecalculatesHeightAndKeyboardHideRemovesCandidateLimit() {
        runOverlayCompose(
            content = {
                Styled {
                    WorkFilterSheet(
                        visible = true,
                        initialFilters = listOf(FilterValue(FilterKeys.DATE, "2025")),
                        showRating = true,
                        onApply = {},
                        onDismissRequest = {},
                        today = fixedToday,
                        tagSource = manyTagSource(14),
                    )
                }
            }
        ) { screen ->
            screen.focusInput("搜索标签")
            screen.showKeyboard(visible = true, heightPx = 560)
            screen.setInputText("dance", WORK_FILTER_TAG_INPUT_TEST_TAG)

            val resultsHeightWithIme =
                requireNotNull(screen.findTag(WORK_FILTER_TAG_RESULTS_TEST_TAG)).boundsInRoot.height

            // 连续多选 6 个标签促使已选标签区换行增高，最新选中标签应自动滚入可见且整体不越界
            (1..6).forEach { index ->
                screen.clickText("舞蹈标签 $index")
                screen.settle()
            }

            val bodyBounds = requireNotNull(screen.findTag(WORK_FILTER_BODY_TEST_TAG)).boundsInRoot
            val titleBounds = requireNotNull(screen.findTag(WORK_FILTER_TAG_TITLE_TEST_TAG)).boundsInRoot
            val inputBounds = requireNotNull(screen.findTag(WORK_FILTER_TAG_INPUT_TEST_TAG)).boundsInRoot
            val resultsAfterWrap = requireNotNull(screen.findTag(WORK_FILTER_TAG_RESULTS_TEST_TAG)).boundsInRoot
            val latestPicked = requireNotNull(screen.findContentDescription("移除标签 舞蹈标签 6")).boundsInRoot

            assertTrue(
                "多选换行后最新选中标签应可见（latestPicked=$latestPicked, body=$bodyBounds）",
                latestPicked.height > 20f && latestPicked.bottom <= inputBounds.top + 4f,
            )
            assertTrue(
                "多选换行后标签标题与搜索框仍可见（title=$titleBounds, input=$inputBounds, body=$bodyBounds）",
                titleBounds.top >= bodyBounds.top - 2f && inputBounds.bottom <= bodyBounds.bottom + 2f,
            )
            assertTrue(
                "已选标签变高后候选区限高应自动收紧且不超出内容区（before=$resultsHeightWithIme, after=${resultsAfterWrap.height}）",
                resultsAfterWrap.height < resultsHeightWithIme &&
                    resultsAfterWrap.bottom <= bodyBounds.bottom + 4f,
            )

            // 收起键盘后去掉限高，候选面板高度应显著舒展
            screen.showKeyboard(visible = false)
            val resultsAfterHide = requireNotNull(screen.findTag(WORK_FILTER_TAG_RESULTS_TEST_TAG)).boundsInRoot
            assertTrue(
                "键盘收起后候选面板应取消限高（withIme=${resultsAfterWrap.height}, withoutIme=${resultsAfterHide.height}）",
                resultsAfterHide.height > resultsAfterWrap.height + 100f,
            )
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-rUS-w400dp-h860dp-xhdpi")
    fun englishTagCandidateOmitsCaseInsensitiveDuplicateSubtitle() {
        val englishTagSource =
            FakeWorkFilterTagSource(
                localEntries =
                    listOf(
                        TagEntry("dance", "舞蹈", "ダンス", "Dance"),
                        TagEntry("miku_expo", "初音未来演唱会", "初音ミクライブ", "miku expo"),
                    )
            )
        runOverlayCompose(
            content = {
                Styled {
                    WorkFilterSheet(
                        visible = true,
                        initialFilters = emptyList(),
                        showRating = false,
                        onApply = {},
                        onDismissRequest = {},
                        today = fixedToday,
                        tagSource = englishTagSource,
                    )
                }
            }
        ) { screen ->
            screen.setInputText("dance", WORK_FILTER_TAG_INPUT_TEST_TAG)
            val danceRow = requireNotNull(screen.findText("Dance"))
            assertEquals(
                "英文下与译名仅大小写不同的原始 ID 不应重复作为副标题显示",
                listOf("Dance"),
                danceRow.config[SemanticsProperties.Text].map { it.text },
            )

            screen.setInputText("miku", WORK_FILTER_TAG_INPUT_TEST_TAG)
            val mikuRow = requireNotNull(screen.findText("miku expo"))
            assertEquals(
                "仅下划线与空格差异的原始 ID 不应重复作为副标题显示",
                listOf("miku expo"),
                mikuRow.config[SemanticsProperties.Text].map { it.text },
            )
        }
    }

    @Test
    fun collapsingMonthSectionIgnoresTapsMidExit() {
        var applied: List<FilterValue>? = null
        var visible by mutableStateOf(true)
        runOverlayCompose(
            content = {
                Styled {
                    WorkFilterSheet(
                        visible = visible,
                        initialFilters = listOf(FilterValue(FilterKeys.DATE, "2025-3")),
                        showRating = false,
                        onApply = { applied = it },
                        onDismissRequest = { visible = false },
                        today = fixedToday,
                        tagSource = sampleTagSource(),
                    )
                }
            }
        ) { screen ->
            // 取消已选年份后在收起动画中途尝试点击月份，不得复活年份
            screen.clickText("2025 年")
            screen.frames(2)
            val collapsingMonth = screen.findText("6 月")
            if (collapsingMonth != null && collapsingMonth.boundsInRoot.height > 10f) {
                screen.tap(collapsingMonth.boundsInRoot.center.x, collapsingMonth.boundsInRoot.center.y)
            }
            screen.settle()
            screen.clickText("确认")
            screen.settle()
            assertEquals("取消年份收起动画中途误触月份不应复活日期筛选", emptyList<FilterValue>(), applied)
        }
    }

    @Test
    fun lateRemoteTagResultsDoNotSnapBackAfterUserScrollsToTopInBothStyles() {
        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            val remoteGate = CompletableDeferred<WorkTagRemoteResult>()
            val remoteEntries =
                (1..12).map { index ->
                    TagEntry("mi_remote_$index", "远端米库 $index", "リモート $index", "Remote Mi $index")
                }
            val remoteTags = remoteEntries.map { Tag(id = it.id, type = "general") }
            val delayedSource =
                FakeWorkFilterTagSource(
                    // 本地仅保留 2 条，远端 12 条只放进 remoteDisplayEntries，确保远端到达时真实撑高候选区
                    localEntries =
                        listOf(
                            TagEntry("hatsune_miku", "初音未来", "初音ミク", "Hatsune Miku"),
                            TagEntry("miku_dance", "初音舞蹈", "ミクダンス", "Miku Dance"),
                        ),
                    remoteDisplayEntries = remoteEntries,
                    remoteHandler = { query ->
                        if (query.equals("mi", ignoreCase = true)) {
                            remoteGate.await()
                        } else {
                            WorkTagRemoteResult.Success(emptyList())
                        }
                    },
                )

            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        WorkFilterSheet(
                            visible = true,
                            initialFilters = listOf(FilterValue(FilterKeys.DATE, "2025")),
                            showRating = true,
                            onApply = {},
                            onDismissRequest = {},
                            today = fixedToday,
                            tagSource = delayedSource,
                        )
                    }
                }
            ) { screen ->
                screen.focusInput("搜索标签")
                screen.showKeyboard(visible = true, heightPx = 560)
                // 输入 mi 命中本地 2 条，同时远端防抖请求被 remoteGate 挂起
                screen.setInputText("mi", WORK_FILTER_TAG_INPUT_TEST_TAG)
                screen.advanceTime(300L)
                assertNotNull("$style 远端到达前本地两条应已显示", screen.findText("初音未来"))
                assertNull("$style 远端到达前不应提前出现远端结果", screen.findText("远端米库 12"))

                // 键盘保持打开，用户手动往下拖把抽屉滚回顶部查看年份行
                val bodyBounds = requireNotNull(screen.findTag(WORK_FILTER_BODY_TEST_TAG)).boundsInRoot
                repeat(4) {
                    val finger = screen.press(bodyBounds.center.x, bodyBounds.top + 36f)
                    finger.moveTo(bodyBounds.center.x, bodyBounds.bottom - 36f, steps = 8, stepMillis = 16)
                    finger.lift()
                    screen.settle()
                }
                val yearRowBefore = requireNotNull(screen.findTag(WORK_FILTER_YEAR_ROW_TEST_TAG)).boundsInRoot
                assertTrue(
                    "$style 滚回顶部后年份行应完整可见（yearRow=$yearRowBefore, body=$bodyBounds）",
                    yearRowBefore.height > 20f &&
                        yearRowBefore.top >= bodyBounds.top - 2f &&
                        yearRowBefore.bottom <= bodyBounds.bottom + 2f,
                )

                // 远端 12 条结果晚到使候选区真实变高：不得把用户从顶部拽回标签区
                remoteGate.complete(WorkTagRemoteResult.Success(remoteTags))
                screen.settle()
                assertNotNull("$style 远端 12 条结果应已合入候选列表", screen.findText("远端米库 12"))
                val yearRowAfter = requireNotNull(screen.findTag(WORK_FILTER_YEAR_ROW_TEST_TAG)).boundsInRoot
                assertTrue(
                    "$style 远端标签结果晚到后不应把已滚回顶部的页面拽回标签区（before=$yearRowBefore, after=$yearRowAfter, body=$bodyBounds）",
                    yearRowAfter.height > 20f &&
                        yearRowAfter.top >= bodyBounds.top - 2f &&
                        yearRowAfter.bottom <= bodyBounds.bottom + 2f,
                )
                assertEquals(
                    "$style 远端结果到达前后年份行位置不应跳变",
                    yearRowBefore.top,
                    yearRowAfter.top,
                    4f,
                )

                // 场景 1：输入新词恢复自动对齐，重新把搜索框带回可见区
                screen.setInputText("mik", WORK_FILTER_TAG_INPUT_TEST_TAG)
                val inputAfterTyping = requireNotNull(screen.findTag(WORK_FILTER_TAG_INPUT_TEST_TAG)).boundsInRoot
                assertTrue(
                    "$style 输入新词后应恢复对齐让搜索框可见（input=$inputAfterTyping, body=$bodyBounds）",
                    inputAfterTyping.height > 20f &&
                        inputAfterTyping.top >= bodyBounds.top - 2f &&
                        inputAfterTyping.bottom <= bodyBounds.bottom + 2f,
                )

                // 场景 2：再次滚回顶部露出搜索框附近，选中标签或轻点搜索框也能恢复对齐
                repeat(4) {
                    val finger = screen.press(bodyBounds.center.x, bodyBounds.top + 36f)
                    finger.moveTo(bodyBounds.center.x, bodyBounds.bottom - 36f, steps = 8, stepMillis = 16)
                    finger.lift()
                    screen.settle()
                }
                screen.clickText("初音未来")
                screen.settle()
                val inputAfterPick = requireNotNull(screen.findTag(WORK_FILTER_TAG_INPUT_TEST_TAG)).boundsInRoot
                assertTrue(
                    "$style 选中标签后应恢复对齐让搜索框可见（input=$inputAfterPick, body=$bodyBounds）",
                    inputAfterPick.height > 20f &&
                        inputAfterPick.top >= bodyBounds.top - 2f &&
                        inputAfterPick.bottom <= bodyBounds.bottom + 2f,
                )
            }
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "zh-rCN-w860dp-h400dp-xhdpi")
    fun landscapeKeyboardKeepsSearchInputAndAtLeastOneCandidateVisibleInBothStyles() {
        val landscapeWidthPx = 1720
        val landscapeHeightPx = 800
        val imeHeightPx = 460
        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            runOverlayCompose(
                screenWidthPx = landscapeWidthPx,
                screenHeightPx = landscapeHeightPx,
                content = {
                    Styled(style = style) {
                        WorkFilterSheet(
                            visible = true,
                            initialFilters = listOf(FilterValue(FilterKeys.DATE, "2025")),
                            showRating = true,
                            onApply = {},
                            onDismissRequest = {},
                            today = fixedToday,
                            tagSource = manyTagSource(14),
                        )
                    }
                },
            ) { screen ->
                screen.focusInput("搜索标签")
                screen.showKeyboard(visible = true, heightPx = imeHeightPx)
                screen.setInputText("dance", WORK_FILTER_TAG_INPUT_TEST_TAG)

                fun assertInputAndCandidateVisible(stage: String, expectedVisibleCandidate: String? = null) {
                    val bodyBounds = requireNotNull(screen.findTag(WORK_FILTER_BODY_TEST_TAG)).boundsInRoot
                    val inputBounds = requireNotNull(screen.findTag(WORK_FILTER_TAG_INPUT_TEST_TAG)).boundsInRoot
                    val resultsBounds = requireNotNull(screen.findTag(WORK_FILTER_TAG_RESULTS_TEST_TAG)).boundsInRoot
                    // 搜索框在 Material 3 下高 56dp（112px），Apple 下高 48dp（96px）
                    val minFullInputHeightPx = 90f
                    assertTrue(
                        "$style 横屏[$stage]搜索框必须完整可见（input=$inputBounds, body=$bodyBounds）",
                        inputBounds.height >= minFullInputHeightPx &&
                            inputBounds.top >= bodyBounds.top - 2f &&
                            inputBounds.bottom <= bodyBounds.bottom + 2f,
                    )
                    assertTrue(
                        "$style 横屏[$stage]候选区应位于搜索框下方且至少容纳一条完整候选（results=$resultsBounds, input=$inputBounds, body=$bodyBounds）",
                        resultsBounds.height >= 120f &&
                            resultsBounds.top >= inputBounds.bottom - 2f &&
                            resultsBounds.bottom <= bodyBounds.bottom + 4f,
                    )
                    if (expectedVisibleCandidate != null) {
                        val candidate = requireNotNull(screen.findText(expectedVisibleCandidate)).boundsInRoot
                        assertTrue(
                            "$style 横屏[$stage]候选「$expectedVisibleCandidate」必须完整可读（candidate=$candidate, results=$resultsBounds）",
                            candidate.height >= 96f &&
                                candidate.top >= resultsBounds.top - 2f &&
                                candidate.bottom <= resultsBounds.bottom + 4f,
                        )
                    } else {
                        val visibleCandidateHeightSum =
                            (1..14).sumOf { index ->
                                val bounds = screen.findText("舞蹈标签 $index")?.boundsInRoot ?: return@sumOf 0
                                val clippedTop = maxOf(bounds.top, resultsBounds.top)
                                val clippedBottom = minOf(bounds.bottom, resultsBounds.bottom)
                                (clippedBottom - clippedTop).coerceAtLeast(0f).toInt()
                            }
                        assertTrue(
                            "$style 横屏[$stage]候选区内应持续可见候选内容（visibleSum=$visibleCandidateHeightSum, results=$resultsBounds）",
                            visibleCandidateHeightSum >= 110,
                        )
                    }
                }

                // 0 个已选标签
                assertInputAndCandidateVisible("0 个已选", expectedVisibleCandidate = "舞蹈标签 1")

                // 选中 1 个标签
                screen.clickText("舞蹈标签 1")
                screen.settle()
                assertInputAndCandidateVisible("1 个已选", expectedVisibleCandidate = "舞蹈标签 1")

                // 连续选中 6 个标签
                (2..6).forEach { index ->
                    val candidate = screen.findText("舞蹈标签 $index")
                    if (candidate == null || candidate.boundsInRoot.height < 20f) {
                        val resultsBounds =
                            requireNotNull(screen.findTag(WORK_FILTER_TAG_RESULTS_TEST_TAG)).boundsInRoot
                        val finger = screen.press(resultsBounds.center.x, resultsBounds.bottom - 12f)
                        finger.moveTo(resultsBounds.center.x, resultsBounds.top + 12f, steps = 6, stepMillis = 16)
                        finger.lift()
                        screen.settle()
                    }
                    screen.clickText("舞蹈标签 $index")
                    screen.settle()
                }
                assertInputAndCandidateVisible("连选 6 个后")

                // 已有 6 个已选标签时重新搜索，候选滚回顶部且搜索框和首条候选完整可见
                screen.setInputText("dance_tag", WORK_FILTER_TAG_INPUT_TEST_TAG)
                assertInputAndCandidateVisible("6 个已选重搜", expectedVisibleCandidate = "舞蹈标签 1")
            }
        }
    }

    @Test
    fun typingQueryWithoutLocalMatchShowsLoadingImmediatelyWithoutEmptyFlash() {
        val firstRemote = CompletableDeferred<WorkTagRemoteResult>()
        val secondRemote = CompletableDeferred<WorkTagRemoteResult>()
        val source =
            FakeWorkFilterTagSource(
                localEntries = emptyList(),
                remoteHandler = { query ->
                    if (query == "zzz") firstRemote.await() else secondRemote.await()
                },
            )
        var query by mutableStateOf("")
        val observedStates = mutableListOf<WorkTagSuggestionState>()

        runOverlayCompose(
            content = {
                Styled {
                    val state = rememberWorkTagSuggestionState(query = query, tagSource = source)
                    observedStates += state
                }
            }
        ) { screen ->
            // 从空白输入首字（无本地匹配）：哪怕 LaunchedEffect 首帧尚未启动，也不得出现 remoteLoading = false 的空结果帧
            query = "zzz"
            screen.frames(1)
            val firstQueryFrames = observedStates.filter { it.trimmedQuery == "zzz" }
            assertTrue("应已触发首帧重组", firstQueryFrames.isNotEmpty())
            assertTrue(
                "输入无本地匹配的关键词时首帧即应处于加载态，不得闪出空结果（frames=$firstQueryFrames）",
                firstQueryFrames.all { it.remoteLoading && it.remoteError == null },
            )

            // 远端返回失败后切换新词：首帧同样直接进入加载态并屏蔽旧词错误
            screen.advanceTime(300L)
            firstRemote.complete(WorkTagRemoteResult.Failure(UiText.Dynamic("网络异常")))
            screen.settle()
            assertEquals("网络异常", (observedStates.last().remoteError as? UiText.Dynamic)?.value)
            assertFalse(observedStates.last().remoteLoading)

            query = "yyy"
            screen.frames(1)
            val secondQueryFrames = observedStates.filter { it.trimmedQuery == "yyy" }
            assertTrue("切换新词后应已触发首帧重组", secondQueryFrames.isNotEmpty())
            assertTrue(
                "切换新词首帧应立即进入加载态且不残留旧词错误（frames=$secondQueryFrames）",
                secondQueryFrames.all { it.remoteLoading && it.remoteError == null },
            )

            screen.advanceTime(300L)
            secondRemote.complete(WorkTagRemoteResult.Success(emptyList()))
            screen.settle()
            assertFalse("远端空返回后应结束加载态", observedStates.last().remoteLoading)
            assertTrue(observedStates.last().suggestions.isEmpty())
        }
    }
}
