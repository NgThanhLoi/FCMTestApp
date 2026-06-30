package com.example

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.example.data.FcmNotificationEntity
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class GreetingScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun greeting_screenshot() {
    val mockNotification = FcmNotificationEntity(
      id = 1,
      title = "Thông báo Thử nghiệm",
      body = "Nội dung thông báo đẩy FCM thật sẽ hiển thị tại đây.",
      dataPayload = "sender=admin, priority=high",
      timestamp = System.currentTimeMillis(),
      isSimulated = false
    )

    composeTestRule.setContent {
      MyApplicationTheme {
        NotificationLogCard(item = mockNotification, onDelete = {})
      }
    }

    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/greeting.png")
  }
}
