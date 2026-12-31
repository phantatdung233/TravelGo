package com.travelgo.app.core.designsystem.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController

/**
 * Bộ điều khiển thống nhất để xoá focus khỏi mọi ô nhập liệu và ẩn bàn phím ảo.
 *
 * Khi có [focusSink] (một vùng chứa không chỉnh sửa nằm ở gốc màn hình), việc chuyển focus sang
 * [focusSink] trước khi `clearFocus` ngăn Android/Compose tự đẩy focus quay ngược lại ô nhập
 * đầu tiên trong cây (nguyên nhân khiến bàn phím không tự ẩn sau khi bấm Search/chọn kết quả).
 */
@Stable
class KeyboardDismissController(
    private val focusManager: FocusManager,
    private val keyboardController: SoftwareKeyboardController?,
    private val focusSink: FocusRequester? = null
) {
    fun dismiss(force: Boolean = true) {
        focusSink?.let { sink ->
            runCatching { sink.requestFocus() }
        }
        focusManager.clearFocus(force = force)
        keyboardController?.hide()
    }
}

private val LocalKeyboardDismissController = compositionLocalOf<KeyboardDismissController?> { null }

@Composable
fun rememberKeyboardDismissController(): KeyboardDismissController {
    LocalKeyboardDismissController.current?.let { return it }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    return remember(focusManager, keyboardController) {
        KeyboardDismissController(
            focusManager = focusManager,
            keyboardController = keyboardController
        )
    }
}

/**
 * Khung chứa gốc quản lý hành vi ẩn bàn phím thống nhất cho một màn hình hoặc sheet:
 * - Cung cấp [KeyboardDismissController] có vùng nhận focus trung tính (không mở bàn phím).
 * - Tự ẩn bàn phím khi chạm vùng trống ngoài ô nhập liệu (`detectTapGestures`).
 * - Tự ẩn bàn phím khi người dùng chủ động kéo cuộn danh sách (`NestedScrollSource.UserInput`),
 *   không bị kích hoạt bởi cuộn lập trình (`scrollToItem`).
 */
@Composable
fun KeyboardDismissContainer(
    modifier: Modifier = Modifier,
    dismissOnTapOutside: Boolean = true,
    dismissOnUserScroll: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusSink = remember { FocusRequester() }
    val controller = remember(focusManager, keyboardController, focusSink) {
        KeyboardDismissController(
            focusManager = focusManager,
            keyboardController = keyboardController,
            focusSink = focusSink
        )
    }
    val scrollConnection = remember(controller) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.getDistanceSquared() > 0f) {
                    controller.dismiss()
                }
                return Offset.Zero
            }
        }
    }

    CompositionLocalProvider(LocalKeyboardDismissController provides controller) {
        Box(
            modifier = modifier
                .focusRequester(focusSink)
                .focusable()
                .then(
                    if (dismissOnTapOutside) {
                        Modifier.pointerInput(controller) {
                            detectTapGestures(onTap = { controller.dismiss() })
                        }
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (dismissOnUserScroll) {
                        Modifier.nestedScroll(scrollConnection)
                    } else {
                        Modifier
                    }
                ),
            content = content
        )
    }
}
