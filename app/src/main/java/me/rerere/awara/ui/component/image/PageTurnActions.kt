package me.rerere.awara.ui.component.image

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara

/** 给第 [page] 张图用的「上一张」「下一张」。开关控制、读屏的动作菜单不会滑动，翻页要另外给动作。 */
@Composable
internal fun pageTurnActions(pager: PagerState, page: Int): List<CustomAccessibilityAction> {
    val scope = rememberCoroutineScope()
    val spec = Awara.motion.page.spec<Float>(0.001f)
    fun turnTo(target: Int, label: String): CustomAccessibilityAction? =
        if (target !in 0 until pager.pageCount) null
        else
            CustomAccessibilityAction(label) {
                scope.launch { pager.animateScrollToPage(target, animationSpec = spec) }
                true
            }
    return listOfNotNull(
        turnTo(page - 1, stringResource(R.string.image_previous)),
        turnTo(page + 1, stringResource(R.string.image_next)),
    )
}
