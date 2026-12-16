package app.materialclock.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.materialclock.BuildConfig

/**
 * The About section: the things an app needs before it can be given to somebody else.
 *
 * Every claim below is checkable against the APK rather than being a promise. That is the whole
 * standard this section is held to. The suite's rule is that *a stale privacy claim is worse than
 * none*, because it is the one thing a user has no way to verify for themselves. So:
 *
 *  - **No `INTERNET` permission**, and not in any merged dependency manifest either. That was
 *    checked, not assumed. An app without it cannot open a socket: the platform refuses, so this
 *    is enforced by Android rather than by the app's good behaviour. It is the only privacy claim
 *    worth making, because it is the only one that does not depend on trusting the developer.
 *  - Every other permission is listed with what it is actually for. A permission list the user has
 *    to interpret is not disclosure.
 *  - The bundled fonts are named with their licences, because two of them are redistributed
 *    binaries and that carries obligations.
 */
@Composable
fun AboutRows() {
    var open by remember { mutableStateOf<AboutPage?>(null) }

    SectionLabel("Giới thiệu")
    NavigateRow(
        title = "Quyền riêng tư",
        subtitle = "Không tài khoản, không theo dõi, không mạng",
        onClick = { open = AboutPage.PRIVACY },
    )
    NavigateRow(
        title = "Quyền",
        subtitle = "Mỗi quyền dùng để làm gì",
        onClick = { open = AboutPage.PERMISSIONS },
    )
    NavigateRow(
        title = "Giấy phép",
        subtitle = "Phông chữ và thư viện",
        onClick = { open = AboutPage.LICENCES },
    )
    Text(
        "Đồng hồ ${BuildConfig.VERSION_NAME}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp),
    )

    open?.let { page ->
        AlertDialog(
            onDismissRequest = { open = null },
            confirmButton = { TextButton(onClick = { open = null }) { Text("Đóng") } },
            title = { Text(page.title) },
            text = {
                Column(
                    Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    page.body.forEach {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
        )
    }
}

private enum class AboutPage(val title: String, val body: List<String>) {

    PRIVACY(
        "Quyền riêng tư",
        listOf(
            "Ứng dụng này không thu thập gì, không gửi gì và không lưu gì ra ngoài thiết bị của bạn.",
            "Không có tài khoản, không phân tích, không báo cáo lỗi và không mã định danh quảng cáo.",
            "Ứng dụng không thể truy cập mạng. Nó không có quyền INTERNET, cả trong khai báo riêng lẫn trong các thư viện đi kèm, nên Android sẽ chặn mọi kết nối. Việc này do hệ điều hành bảo đảm, không phụ thuộc vào ứng dụng, và bạn có thể tự kiểm tra trong danh sách quyền.",
            "Báo thức, hẹn giờ, giờ thế giới và các tùy chọn nằm trong một tệp ở vùng lưu trữ riêng của ứng dụng. Không ứng dụng nào khác đọc được. Gỡ ứng dụng là xóa tệp này.",
            "Tính năng sao lưu của Android có thể chép tệp đó lên tài khoản Google của bạn nếu bạn bật sao lưu thiết bị. Bạn kiểm soát việc này trong Cài đặt › Google › Sao lưu, và đó là cách duy nhất dữ liệu rời khỏi điện thoại.",
            "Âm báo thức được phát từ nhạc chuông có sẵn trên máy. Việc chọn một âm chỉ ghi lại bạn đã chọn âm nào, không gì thêm.",
        ),
    ),

    PERMISSIONS(
        "Quyền",
        listOf(
            "Báo thức và lời nhắc (USE_EXACT_ALARM): để app reo đúng phút bạn đặt. Báo thức không chính xác bị hệ thống gộp lại và có thể lệch nhiều phút, như vậy không còn là báo thức.",
            "Thông báo (POST_NOTIFICATIONS): cho báo thức đang reo, và cho hẹn giờ, bấm giờ bạn điều khiển được từ thanh thông báo.",
            "Thông báo toàn màn hình (USE_FULL_SCREEN_INTENT): để báo thức đang reo chiếm màn hình khóa thay vì chỉ là một biểu ngữ khó thấy.",
            "Chạy khi khởi động (RECEIVE_BOOT_COMPLETED): vì báo thức do hệ thống giữ và mất khi khởi động lại, nên app đặt lại chúng khi máy bật. Lúc đó nó không làm gì khác và không chạy nền.",
            "Dịch vụ nền (FOREGROUND_SERVICE, …_MEDIA_PLAYBACK): chỉ chạy khi báo thức thật sự đang reo, để âm thanh không bị tắt giữa chừng. Hẹn giờ và bấm giờ không dùng dịch vụ nào, thông báo của chúng tự cập nhật.",
            "Rung (VIBRATE): cho báo thức và hẹn giờ đặt chế độ rung.",
            "Giữ màn hình sáng (WAKE_LOCK): giữ màn hình bật khi báo thức reo.",
            "Ứng dụng không có quyền INTERNET, vị trí, danh bạ, lưu trữ hay micro.",
        ),
    ),

    LICENCES(
        "Giấy phép",
        listOf(
            "Ứng dụng này phát hành theo GPL-3.0 vì có chứa mã chuyển thể từ Tomato (nsh07, GPL-3.0): kiểu hàng cài đặt dạng phân đoạn. Phần gốc từ dự án material-clock (Rayane Bouafia) theo giấy phép MIT. Toàn văn nằm trong các tệp LICENSE đi kèm mã nguồn.",
            "Các phông chữ đi kèm không theo giấy phép này mà theo SIL Open Font License 1.1, toàn văn tại openfontlicense.org.",
            "Google Sans Flex. Bản quyền 2015 Google LLC. SIL Open Font License 1.1. Có chỉnh sửa: các bộ ký tự theo từng hệ chữ mà Google cung cấp được gộp thành một phông biến thiên vì Android không nạp được woff2. Nét chữ và cả sáu trục giữ nguyên.",
            "Noto Sans Arabic. Bản quyền 2022 The Noto Project Authors. SIL Open Font License 1.1. Có chỉnh sửa: bộ mười ký tự (U+0660–0669) cho chữ số Ả Rập phương Đông của tiện ích, vì Google Sans Flex không có chữ Ả Rập.",
            "Jetpack Compose, AndroidX, Material Symbols và androidx.graphics.shapes theo giấy phép Apache 2.0, bản quyền The Android Open Source Project và Google LLC.",
            "Google, Google Sans, Material, Android và Pixel là nhãn hiệu của Google LLC. Ứng dụng này không liên kết, không được tài trợ và không được Google bảo chứng. Đây là bản tái hiện độc lập của một thiết kế Material 3 Expressive đã công bố.",
        ),
    ),

}
