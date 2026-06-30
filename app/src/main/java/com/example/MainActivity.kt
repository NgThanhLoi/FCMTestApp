package com.example

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.FcmNotificationEntity
import com.example.ui.FcmViewModel
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: FcmViewModel by viewModels()
    private var tokenReceiver: BroadcastReceiver? = null
    private var messageReceiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                FcmApp(viewModel = viewModel)
            }
        }

        // Register broadcast receivers for real-time foreground updates
        registerTokenAndMessageReceivers()
    }

    private fun registerTokenAndMessageReceivers() {
        tokenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val token = intent?.getStringExtra("token")
                if (token != null) {
                    viewModel.updateTokenDirectly(token)
                }
            }
        }
        
        messageReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val title = intent?.getStringExtra("title") ?: "New Message"
                val body = intent?.getStringExtra("body") ?: ""
                Toast.makeText(this@MainActivity, "🔔 Nhận tin nhắn: $title\n$body", Toast.LENGTH_LONG).show()
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(tokenReceiver, IntentFilter("com.example.fcm.TOKEN_UPDATE"), RECEIVER_NOT_EXPORTED)
            registerReceiver(messageReceiver, IntentFilter("com.example.fcm.MESSAGE_RECEIVED"), RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(tokenReceiver, IntentFilter("com.example.fcm.TOKEN_UPDATE"))
            registerReceiver(messageReceiver, IntentFilter("com.example.fcm.MESSAGE_RECEIVED"))
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        tokenReceiver?.let { unregisterReceiver(it) }
        messageReceiver?.let { unregisterReceiver(it) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FcmApp(viewModel: FcmViewModel) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val isFirebaseInit by viewModel.isFirebaseInit.collectAsState()
    val firebaseError by viewModel.firebaseError.collectAsState()
    val fcmToken by viewModel.fcmToken.collectAsState()
    val notifications by viewModel.notifications.collectAsState()

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Tổng quan", "Giả lập FCM", "Cấu hình")

    // Handling notification permission on Android 13+
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotificationPermission = isGranted
        if (isGranted) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Đã cấp quyền thông báo thành công!")
            }
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Quyền thông báo bị từ chối. Bạn sẽ không nhận được popup đẩy!")
            }
        }
    }

    // Trigger permission dialog on start
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "FCM Notification Center",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (isFirebaseInit) "Firebase: Hoạt động" else "Firebase: Chưa cấu hình",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            color = if (isFirebaseInit) Color(0xFF4CAF50) else Color(0xFFFF9800)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.fetchFcmToken()
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Đang cập nhật mã FCM Token...")
                            }
                        },
                        modifier = Modifier.testTag("refresh_token_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Tải lại Token")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Android 13+ Notification Permission Banner
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Info, contentDescription = "Cảnh báo", tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Vui lòng cấp quyền thông báo để hiển thị đẩy tin nhắn trực quan.",
                                fontSize = 13.sp,
                                lineHeight = 16.sp
                            )
                        }
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.padding(start = 8.dp)
                        ) {
                            Text("Cấp quyền", fontSize = 12.sp)
                        }
                    }
                }
            }

            // Tab Navigation Row
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
                    )
                }
            }

            // Tab Contents
            Box(modifier = Modifier.weight(1f)) {
                when (selectedTab) {
                    0 -> OverviewTab(
                        isFirebaseInit = isFirebaseInit,
                        fcmToken = fcmToken,
                        notifications = notifications,
                        viewModel = viewModel,
                        snackbarHostState = snackbarHostState
                    )
                    1 -> SimulatorTab(
                        viewModel = viewModel,
                        snackbarHostState = snackbarHostState
                    )
                    2 -> ConfigurationTab(
                        isFirebaseInit = isFirebaseInit,
                        firebaseError = firebaseError,
                        viewModel = viewModel,
                        snackbarHostState = snackbarHostState
                    )
                }
            }
        }
    }
}

@Composable
fun OverviewTab(
    isFirebaseInit: Boolean,
    fcmToken: String?,
    notifications: List<FcmNotificationEntity>,
    viewModel: FcmViewModel,
    snackbarHostState: SnackbarHostState
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // FCM Token Display Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val isSandbox = fcmToken?.startsWith("sandbox_") == true
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(
                                        color = if (isFirebaseInit && !isSandbox) Color(0xFF4CAF50) else Color(0xFFFF9800),
                                        shape = CircleShape
                                    )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isSandbox) "Mã thiết bị (Sandbox Testing Token)" else "Mã thiết bị (FCM Registration Token)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        
                        Row {
                            IconButton(
                                onClick = {
                                    if (!fcmToken.isNullOrBlank() && !fcmToken.startsWith("Failed") && !fcmToken.startsWith("Firebase")) {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clip = ClipData.newPlainText("FCM Token", fcmToken)
                                        clipboard.setPrimaryClip(clip)
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("Đã sao chép mã token vào khay nhớ tạm!")
                                        }
                                    } else {
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("Không có mã Token hợp lệ để sao chép.")
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("copy_token_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Sao chép Token", modifier = Modifier.size(20.dp))
                            }
                            
                            IconButton(
                                onClick = {
                                    if (!fcmToken.isNullOrBlank()) {
                                        val sendIntent: Intent = Intent().apply {
                                            action = Intent.ACTION_SEND
                                            putExtra(Intent.EXTRA_TEXT, fcmToken)
                                            type = "text/plain"
                                        }
                                        val shareIntent = Intent.createChooser(sendIntent, "Chia sẻ FCM Token")
                                        context.startActivity(shareIntent)
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Chia sẻ Token", modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val displayToken = fcmToken ?: "Đang tải mã thiết bị..."
                    val isSandbox = displayToken.startsWith("sandbox_")
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = displayToken,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = if (displayToken.startsWith("Failed") || displayToken.startsWith("Firebase")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(10.dp))
                    if (isSandbox) {
                        Text(
                            text = "⚠️ Chế độ Chạy thử (Sandbox Mode): Hiện tại chưa có file google-services.json hoặc chưa kết nối động Firebase. Bạn có thể tự do dùng tab 'Giả lập FCM' để bắn thử tin nhắn ngay lập tức!",
                            fontSize = 11.sp,
                            color = Color(0xFFFF9800),
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    } else {
                        Text(
                            text = "✅ Đã đồng bộ Live FCM! Bạn có thể gửi thông báo đẩy thật trực tiếp từ Firebase Console hoặc cURL bên dưới.",
                            fontSize = 11.sp,
                            color = Color(0xFF4CAF50),
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Test cURL Guide section (only if token is loaded and Firebase is initialized)
        val isSandboxToken = fcmToken?.startsWith("sandbox_") == true
        if (isFirebaseInit && fcmToken != null && !isSandboxToken && !fcmToken.contains("Failed") && !fcmToken.contains("Firebase")) {
            item {
                var selectedCurlProtocol by remember { mutableStateOf(0) } // 0 = v1, 1 = legacy
                val projectId = remember(isFirebaseInit) {
                    try {
                        com.google.firebase.FirebaseApp.getInstance().options.projectId ?: "YOUR_PROJECT_ID"
                    } catch (e: Exception) {
                        "YOUR_PROJECT_ID"
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, contentDescription = "Developer Options", tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Lệnh Test cURL",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Bạn có thể dùng lệnh cURL này để gửi trực tiếp thông báo thật đến thiết bị này qua terminal máy tính:",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        
                        // Tab Selector
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                                .padding(2.dp)
                        ) {
                            listOf("FCM HTTP v1 (Khuyên dùng)", "Legacy API (Lỗi thời)").forEachIndexed { index, title ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(
                                            if (selectedCurlProtocol == index) MaterialTheme.colorScheme.surface else Color.Transparent,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable { selectedCurlProtocol = index }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = title,
                                        fontSize = 11.sp,
                                        fontWeight = if (selectedCurlProtocol == index) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selectedCurlProtocol == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        
                        val curlCommand = if (selectedCurlProtocol == 0) {
                            // HTTP v1 API
                            "curl -X POST \\\n" +
                            "  -H \"Authorization: Bearer YOUR_OAUTH2_ACCESS_TOKEN\" \\\n" +
                            "  -H \"Content-Type: application/json\" \\\n" +
                            "  -d '{\n" +
                            "    \"message\": {\n" +
                            "      \"token\": \"$fcmToken\",\n" +
                            "      \"notification\": {\n" +
                            "        \"title\": \"Xin chào từ cURL V1!\",\n" +
                            "        \"body\": \"Nội dung tin nhắn thử nghiệm thật\"\n" +
                            "      },\n" +
                            "      \"data\": {\n" +
                            "        \"user\": \"admin\",\n" +
                            "        \"priority\": \"high\"\n" +
                            "      }\n" +
                            "    }\n" +
                            "  }' \\\n" +
                            "  \"https://fcm.googleapis.com/v1/projects/$projectId/messages:send\""
                        } else {
                            // Legacy API
                            "curl -X POST \\\n" +
                            "  -H \"Authorization: key=YOUR_LEGACY_SERVER_KEY\" \\\n" +
                            "  -H \"Content-Type: application/json\" \\\n" +
                            "  -d '{\n" +
                            "    \"to\": \"$fcmToken\",\n" +
                            "    \"notification\": {\n" +
                            "      \"title\": \"Xin chào từ cURL!\",\n" +
                            "      \"body\": \"Nội dung tin nhắn thử nghiệm thật\"\n" +
                            "    },\n" +
                            "    \"data\": {\n" +
                            "      \"user\": \"admin\",\n" +
                            "      \"priority\": \"high\"\n" +
                            "    }\n" +
                            "  }' \\\n" +
                            "  \"https://fcm.googleapis.com/fcm/send\""
                        }

                        Text(
                            text = if (selectedCurlProtocol == 0) {
                                "💡 HTTP v1 API yêu cầu mã OAuth2 Access Token tạm thời (Bearer). Bạn có thể lấy token bằng lệnh: 'gcloud auth application-default print-access-token' hoặc thông qua Google Auth Library."
                            } else {
                                "⚠️ Legacy API đã bị Google khai tử (bắt đầu từ tháng 6/2024). Lệnh này có thể không hoạt động hoặc trả về lỗi 401/404."
                            },
                            fontSize = 11.sp,
                            color = if (selectedCurlProtocol == 0) MaterialTheme.colorScheme.primary else Color(0xFFFF9800),
                            lineHeight = 15.sp
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = curlCommand,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("FCM curl", curlCommand)
                                clipboard.setPrimaryClip(clip)
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Đã sao chép câu lệnh cURL vào bộ nhớ tạm!")
                                }
                            },
                            modifier = Modifier.align(Alignment.End),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Send, contentDescription = "Copy", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy cURL", fontSize = 12.sp)
                        }
                    }
                }
            }
        } else {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, contentDescription = "Hướng dẫn", tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Cách liên kết Firebase thật của bạn",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "1. Mở Firebase Console -> Cài đặt dự án.\n" +
                                   "2. Thêm một ứng dụng Android với Package Name:\n    com.aistudio.fcmtester.gwyqtz\n" +
                                   "3. Copy các trường thông tin từ web/app config:\n    API Key, App ID, Project ID, Sender ID.\n" +
                                   "4. Nhập vào tab 'Cấu hình' trong app này để kết nối và nhận Token thật ngay lập tức!",
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Section header for received messages log
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Lịch sử nhận tin nhắn (${notifications.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (notifications.isNotEmpty()) {
                    Button(
                        onClick = { viewModel.clearAllNotifications() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.1f), contentColor = MaterialTheme.colorScheme.error),
                        contentPadding = RowDefaults_buttonContentPadding(),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("clear_all_button")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Xóa hết", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Xóa tất cả", fontSize = 12.sp)
                    }
                }
            }
        }

        // List of logs
        if (notifications.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.Notifications,
                        contentDescription = "Chưa có tin nhắn",
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Chưa nhận tin nhắn nào",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Vui lòng gửi FCM từ bảng điều khiển Firebase,\nchạy cURL ở trên hoặc thử công cụ 'Giả lập FCM'.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )
                }
            }
        } else {
            items(notifications, key = { it.id }) { item ->
                NotificationLogCard(item = item, onDelete = { viewModel.deleteNotification(item.id) })
            }
        }
    }
}

// Utility extension for padding configuration in Compose
private fun RowDefaults_buttonContentPadding() = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
private fun PaddingValues(horizontal: androidx.compose.ui.unit.Dp, vertical: androidx.compose.ui.unit.Dp) = 
    androidx.compose.foundation.layout.PaddingValues(horizontal, vertical)


@Composable
fun NotificationLogCard(item: FcmNotificationEntity, onDelete: () -> Unit) {
    val formattedTime = remember(item.timestamp) {
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
        sdf.format(Date(item.timestamp))
    }
    
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (item.isSimulated) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.25f) 
                             else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .background(
                                    color = if (item.isSimulated) Color(0xFFFF9800) else Color(0xFF2196F3),
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (item.isSimulated) "GIẢ LẬP" else "TỪ FCM",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formattedTime,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = item.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Xóa dòng log này",
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.body,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            Divider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f))
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "Dữ liệu kèm theo (Data Payload):",
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    .padding(8.dp)
            ) {
                Text(
                    text = item.dataPayload,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SimulatorTab(
    viewModel: FcmViewModel,
    snackbarHostState: SnackbarHostState
) {
    val coroutineScope = rememberCoroutineScope()
    var simTitle by remember { mutableStateOf("Tin nhắn thử nghiệm") }
    var simBody by remember { mutableStateOf("Nội dung thông báo giả lập trong môi trường FCM Tester!") }
    var simPayload by remember { mutableStateOf("source=in_app_simulator, test_id=101, custom_user=loint") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Trình Giả Lập Inbound Message",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Vì tạo ứng dụng FCM trên thiết bị mô phỏng hoặc chưa thiết lập cấu hình đầy đủ có thể mất nhiều thời gian, bạn có thể kiểm tra hiệu ứng thông báo và khả năng lưu trữ dữ liệu của ứng dụng bằng trình mô phỏng thông báo này.",
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    OutlinedTextField(
                        value = simTitle,
                        onValueChange = { simTitle = it },
                        label = { Text("Tiêu đề thông báo") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sim_title_input"),
                        singleLine = true
                    )
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    OutlinedTextField(
                        value = simBody,
                        onValueChange = { simBody = it },
                        label = { Text("Nội dung thông báo") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sim_body_input"),
                        minLines = 2
                    )
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    OutlinedTextField(
                        value = simPayload,
                        onValueChange = { simPayload = it },
                        label = { Text("Dữ liệu kèm theo (Data key=val, separated by comma)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sim_payload_input"),
                        singleLine = true
                    )
                    
                    Spacer(modifier = Modifier.height(20.dp))
                    
                    Button(
                        onClick = {
                            viewModel.simulateIncomingNotification(simTitle, simBody, simPayload)
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Đã kích hoạt giả lập! Bạn sẽ nhận được thông báo ngay lập tức.")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("simulate_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Chạy giả lập")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Bắn thông báo giả lập", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ConfigurationTab(
    isFirebaseInit: Boolean,
    firebaseError: String?,
    viewModel: FcmViewModel,
    snackbarHostState: SnackbarHostState
) {
    val coroutineScope = rememberCoroutineScope()
    
    // Custom dynamically initialized Firebase credentials
    var apiKey by remember { mutableStateOf("") }
    var appId by remember { mutableStateOf("") }
    var projectId by remember { mutableStateOf("") }
    var senderId by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Current status card
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isFirebaseInit) Color(0xFFE8F5E9) else Color(0xFFFFF3E0)
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .background(if (isFirebaseInit) Color(0xFF4CAF50) else Color(0xFFFF9800), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isFirebaseInit) "Cấu hình Firebase: ĐÃ LIÊN KẾT" else "Cấu hình Firebase: CHƯA ĐỒNG BỘ",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (isFirebaseInit) Color(0xFF2E7D32) else Color(0xFFE65100)
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isFirebaseInit) {
                            "Hệ thống đã nhận diện được file cấu hình Firebase hoặc đã được khởi tạo động thủ công thành công. Bạn đã sẵn sàng để nhận thông báo đẩy."
                        } else {
                            "Không tìm thấy file 'google-services.json' trong thư mục app/ của mã nguồn. Do đó, SDK Firebase không thể tự khởi tạo.\n\n" +
                            "Lỗi hệ thống: $firebaseError"
                        },
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = if (isFirebaseInit) Color(0xFF1B5E20) else Color(0xFF5D4037)
                    )
                }
            }
        }

        // Programmatic configuration wizard
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Khởi tạo động thủ công (Không cần Build lại APK)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Nếu bạn muốn chạy thử nghiệm trực tiếp với dự án Firebase của riêng bạn mà không muốn thêm file 'google-services.json' rồi build lại APK, hãy điền thông tin cấu hình từ trang quản trị Firebase Console của bạn vào đây:",
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key (apiKey)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = appId,
                        onValueChange = { appId = it },
                        label = { Text("App ID (applicationId)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = projectId,
                        onValueChange = { projectId = it },
                        label = { Text("Project ID (projectId)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = senderId,
                        onValueChange = { senderId = it },
                        label = { Text("Sender ID / GCM ID (messagingSenderId)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    
                    Spacer(modifier = Modifier.height(20.dp))
                    
                    Button(
                        onClick = {
                            if (apiKey.isBlank() || appId.isBlank() || projectId.isBlank() || senderId.isBlank()) {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Vui lòng điền đầy đủ cả 4 trường thông tin!")
                                }
                            } else {
                                val success = viewModel.initializeCustomFirebase(
                                    apiKey = apiKey.trim(),
                                    appId = appId.trim(),
                                    projectId = projectId.trim(),
                                    senderId = senderId.trim()
                                )
                                coroutineScope.launch {
                                    if (success) {
                                        snackbarHostState.showSnackbar("Khởi tạo Firebase thành công! Đang lấy Token mới...")
                                    } else {
                                        snackbarHostState.showSnackbar("Khởi tạo thất bại: ${viewModel.firebaseError.value}")
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Cập nhật")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kết nối Firebase động", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}
