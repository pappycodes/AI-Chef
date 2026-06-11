package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.WebView
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebViewClient
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.GeneratedRecipeJson
import com.example.data.model.*
import com.example.ui.MealPlanUiState
import com.example.ui.PantryChefViewModel
import com.example.ui.RecipeUiState
import com.example.ui.OnboardingFlowView
import com.example.ui.SubstitutionUiState
import com.example.ui.NutrientEstimator
import com.example.ui.IngredientEstimation
import com.example.ui.theme.MyApplicationTheme
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {

    private val viewModel: PantryChefViewModel by viewModels()
    private var speechRecognizer: SpeechRecognizer? = null
    private var speechIntent: Intent? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Setup native speech recognition
        initSpeechRecognizer()

        setContent {
            MyApplicationTheme {
                val activeCookingRecipe by viewModel.activeCookingRecipe.collectAsStateWithLifecycle()
                val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (userProfile == null || !userProfile!!.completedOnboarding) {
                        OnboardingFlowView(
                            viewModel = viewModel,
                            onComplete = {}
                        )
                    } else if (activeCookingRecipe != null) {
                        // Enter Voice Assistant hands-free cooking mode
                        CookingModeView(
                            viewModel = viewModel,
                            onListenTrigger = { startListeningSpeech() },
                            onStopListenTrigger = { stopListeningSpeech() },
                            onClose = { viewModel.stopCooking() }
                        )
                    } else {
                        MainDashboard(
                            viewModel = viewModel,
                            onScanRequest = { startListeningSpeech() }
                        )
                    }
                }
            }
        }
    }

    private fun initSpeechRecognizer() {
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }

            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    viewModel.setSpeechRecognitionState(true)
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    viewModel.setSpeechRecognitionState(false)
                }
                override fun onError(error: Int) {
                    viewModel.setSpeechRecognitionState(false)
                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                        SpeechRecognizer.ERROR_CLIENT -> "Client side error"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient permissions - Please grant Microphone access"
                        SpeechRecognizer.ERROR_NETWORK -> "Network error"
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
                        SpeechRecognizer.ERROR_NO_MATCH -> "No command heard"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice recognizer is busy"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech timeout"
                        else -> "Speech understanding glitch"
                    }
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onResults(results: Bundle?) {
                    viewModel.setSpeechRecognitionState(false)
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!matches.isNullOrEmpty()) {
                        val spokenText = matches[0]
                        viewModel.handleVoiceCommand(spokenText)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun startListeningSpeech() {
        val permissionCheck = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
        if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
            try {
                speechRecognizer?.startListening(speechIntent)
            } catch (e: Exception) {
                Toast.makeText(this, "Could not start voice controller", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "Please grant Microphone permission in your app settings", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopListeningSpeech() {
        try {
            speechRecognizer?.stopListening()
            viewModel.setSpeechRecognitionState(false)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        speechRecognizer?.destroy()
    }
}

// --- PANTRY CHEF DESIGN EXTENSIONS ---

@Composable
fun SleekHeader(
    title: String,
    greeting: String = "Good Morning",
    showAvatar: Boolean = true,
    onAvatarClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = greeting.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier.padding(bottom = 2.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color.Black
            )
        }
        if (showAvatar) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEFEFEF))
                    .border(1.5.dp, Color.Black, CircleShape)
                    .clickable { onAvatarClick() }
                    .shadow(1.dp, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Profile",
                    tint = Color.Black,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

// --- NAVIGATION SHELLS ---

enum class Screen(val title: String, val iconSelected: ImageVector, val iconUnselected: ImageVector) {
    PANTRY("Pantry", Icons.Filled.Kitchen, Icons.Outlined.Kitchen),
    CHEF("AI Chef", Icons.Filled.Restaurant, Icons.Outlined.Restaurant),
    PLANNER("Meal Plan", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    NUTRITION("Log", Icons.Filled.Analytics, Icons.Outlined.Analytics),
    GROCERIES("List", Icons.Filled.ShoppingCart, Icons.Outlined.ShoppingCart)
}

@Composable
fun MainDashboard(
    viewModel: PantryChefViewModel,
    onScanRequest: () -> Unit
) {
    var currentScreen by remember { mutableStateOf(Screen.PANTRY) }
    var showProfileDialog by remember { mutableStateOf(false) }
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()

    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    val isWideScreen = screenWidthDp >= 600

    if (showProfileDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            confirmButton = {
                TextButton(
                    onClick = { showProfileDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.Black)
                ) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        val profile = userProfile
                        if (profile != null) {
                            viewModel.saveUserProfile(profile.copy(completedOnboarding = false))
                        }
                        showProfileDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Edit / Reset Profile Form 🧑‍🍳")
                }
            },
            title = {
                Text(
                    text = "Chef Kitchen Guidelines",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.Black
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Your custom culinary preferences guide recipes, meal plans, and stock recommendations automatically:",
                        fontSize = 13.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    userProfile?.let { prof ->
                        ProfileSummaryField(label = "Chef Name", value = prof.name)
                        ProfileSummaryField(label = "Allergies List", value = prof.allergies.takeIf { it.isNotBlank() } ?: "None configured")
                        ProfileSummaryField(label = "Favorite Ingredients", value = prof.favouriteIngredients.takeIf { it.isNotBlank() } ?: "None configured")
                        ProfileSummaryField(label = "Favorite Cuisines", value = prof.favouriteFood.takeIf { it.isNotBlank() } ?: "None configured")
                        ProfileSummaryField(label = "Skills Level", value = prof.cookingLevel)
                    }
                }
            },
            containerColor = Color.White,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.padding(16.dp)
        )
    }

    if (isWideScreen) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            NavigationRail(
                containerColor = Color(0xFFF3EFEF),
                header = {
                    Box(modifier = Modifier.padding(vertical = 24.dp)) {
                        Icon(
                            imageVector = Icons.Default.Kitchen,
                            contentDescription = "Pantry AI",
                            tint = Color.Black,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                },
                modifier = Modifier.border(width = 1.dp, color = Color(0xFFE6E0E9).copy(alpha = 0.5f))
            ) {
                Spacer(modifier = Modifier.weight(1f))
                Screen.values().forEach { screen ->
                    val isSelected = currentScreen == screen
                    NavigationRailItem(
                        selected = isSelected,
                        onClick = { currentScreen = screen },
                        icon = {
                            Icon(
                                imageVector = if (isSelected) screen.iconSelected else screen.iconUnselected,
                                contentDescription = screen.title
                            )
                        },
                        label = { Text(screen.title, fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = Color.Black,
                            selectedTextColor = Color.Black,
                            indicatorColor = Color(0xFFE2E2E2),
                            unselectedIconColor = Color(0xFF666666),
                            unselectedTextColor = Color(0xFF666666)
                        ),
                        modifier = Modifier
                            .testTag("nav_tab_${screen.name.lowercase(Locale.ROOT)}")
                            .padding(vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1000.dp)
                ) {
                    when (currentScreen) {
                        Screen.PANTRY -> PantryScreen(viewModel = viewModel, onAvatarClick = { showProfileDialog = true })
                        Screen.CHEF -> ChefScreen(viewModel = viewModel, onAvatarClick = { showProfileDialog = true })
                        Screen.PLANNER -> PlannerScreen(viewModel = viewModel, onAvatarClick = { showProfileDialog = true })
                        Screen.NUTRITION -> NutritionScreen(viewModel = viewModel, onAvatarClick = { showProfileDialog = true })
                        Screen.GROCERIES -> GroceryScreen(viewModel = viewModel, onAvatarClick = { showProfileDialog = true })
                    }
                }
            }
        }
    } else {
        Scaffold(
            bottomBar = {
                NavigationBar(
                    containerColor = Color(0xFFF3EFEF),
                    tonalElevation = 0.dp,
                    modifier = Modifier.border(width = 1.dp, color = Color(0xFFE6E0E9))
                ) {
                    Screen.values().forEach { screen ->
                        val isSelected = currentScreen == screen
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { currentScreen = screen },
                            icon = {
                                Icon(
                                    imageVector = if (isSelected) screen.iconSelected else screen.iconUnselected,
                                    contentDescription = screen.title
                                )
                            },
                            label = { Text(screen.title, fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.Black,
                                selectedTextColor = Color.Black,
                                indicatorColor = Color(0xFFE2E2E2),
                                unselectedIconColor = Color(0xFF666666),
                                unselectedTextColor = Color(0xFF666666)
                            ),
                            modifier = Modifier.testTag("nav_tab_${screen.name.lowercase(Locale.ROOT)}")
                        )
                    }
                }
            },
            contentWindowInsets = WindowInsets.safeDrawing
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    when (currentScreen) {
                        Screen.PANTRY -> PantryScreen(viewModel = viewModel, onAvatarClick = { showProfileDialog = true })
                        Screen.CHEF -> ChefScreen(viewModel = viewModel, onAvatarClick = { showProfileDialog = true })
                        Screen.PLANNER -> PlannerScreen(viewModel = viewModel, onAvatarClick = { showProfileDialog = true })
                        Screen.NUTRITION -> NutritionScreen(viewModel = viewModel, onAvatarClick = { showProfileDialog = true })
                        Screen.GROCERIES -> GroceryScreen(viewModel = viewModel, onAvatarClick = { showProfileDialog = true })
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileSummaryField(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(text = label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.Black)
    }
}

// --- 1. PANTRY SCREEN ---

@Composable
fun PantryScreen(viewModel: PantryChefViewModel, onAvatarClick: () -> Unit = {}) {
    val items by viewModel.pantryItems.collectAsStateWithLifecycle()
    var nameInput by remember { mutableStateOf("") }
    var qtyInput by remember { mutableStateOf("") }
    var selectedImageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedImageUri = uri
            try {
                selectedImageBitmap = if (Build.VERSION.SDK_INT < 28) {
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                } else {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source)
                }
            } catch (e: IOException) {
                e.printStackTrace()
                Toast.makeText(context, "Could not load selected image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            selectedImageBitmap = bitmap
            selectedImageUri = null
        }
    }

    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    val isWideScreen = screenWidthDp >= 600
    val isNarrowScreen = screenWidthDp <= 360

    val paddingPx = if (isNarrowScreen) 12.dp else 16.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SleekHeader(
            title = "Kitchen AI",
            greeting = if (isNarrowScreen) "Pantry" else "Good Morning",
            onAvatarClick = onAvatarClick
        )

        if (isWideScreen) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = paddingPx),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.2f)
                        .verticalScroll(rememberScrollState())
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFCAC4D0)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column {
                                    Text(
                                        text = "Available Today",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Black
                                    )
                                    Text(
                                        text = "${items.size} Items in Stock",
                                        fontSize = 12.sp,
                                        color = Color.Black
                                    )
                                }
                                val expiringCount = if (items.isNotEmpty()) (items.size / 4).coerceAtLeast(1) else 0
                                if (expiringCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFD7E3FF)
                                    ) {
                                        Text(
                                            text = "$expiringCount EXPIRING SOON",
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color(0xFF001B3D),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF3EFEF))
                                .border(1.dp, Color(0xFFE6E0E9), CircleShape)
                                .clickable { /* Trigger scan request */ }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoCamera,
                                contentDescription = "Scan",
                                tint = Color(0xFF49454F),
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(20.dp)
                            )
                            Text(
                                text = "Scan your pantry ingredients...",
                                color = Color(0xFF49454F),
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Voice command",
                                tint = Color(0xFF6750A4),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Add Available Ingredient",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = nameInput,
                                    onValueChange = { nameInput = it },
                                    label = { Text("Name (e.g. Tomatoes)", fontSize = 11.sp) },
                                    modifier = Modifier
                                        .weight(1.5f)
                                        .testTag("ingredient_name_input"),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                    )
                                )

                                OutlinedTextField(
                                    value = qtyInput,
                                    onValueChange = { qtyInput = it },
                                    label = { Text("Qty (e.g. 3 pcs)", fontSize = 11.sp) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ingredient_qty_input"),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { galleryLauncher.launch("image/*") }) {
                                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Choose from gallery")
                                }
                                IconButton(onClick = { cameraLauncher.launch() }) {
                                    Icon(Icons.Outlined.CameraAlt, contentDescription = "Take snapshot")
                                }

                                if (selectedImageBitmap != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.surface, CircleShape)
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = "Attached",
                                            tint = Color(0xFF4CAF50),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Attached", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface)
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remove",
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clickable {
                                                    selectedImageBitmap = null
                                                    selectedImageUri = null
                                                },
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.weight(1f))

                                Button(
                                    onClick = {
                                        if (nameInput.isNotBlank()) {
                                            val saveUriString = selectedImageUri?.toString() ?: ""
                                            viewModel.addPantryItem(
                                                name = nameInput.trim(),
                                                quantity = if (qtyInput.isBlank()) "As needed" else qtyInput.trim(),
                                                imagePath = if (saveUriString.isNotEmpty()) saveUriString else null
                                            )
                                            nameInput = ""
                                            qtyInput = ""
                                            selectedImageBitmap = null
                                            selectedImageUri = null
                                            focusManager.clearFocus()
                                        }
                                    },
                                    modifier = Modifier.testTag("add_item_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text("Add", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1.0f)
                ) {
                    if (items.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.Kitchen,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.outline
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "Your pantry is empty",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Stored Ingredients (${items.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(onClick = { viewModel.clearPantry() }) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("Clear All", fontSize = 11.sp)
                            }
                        }

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(items) { item ->
                                PantryListItem(item = item, viewModel = viewModel)
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = paddingPx)
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = paddingPx),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFCAC4D0)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = "Available Today",
                                    fontSize = if (isNarrowScreen) 13.sp else 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.Black
                                )
                                Text(
                                    text = "${items.size} Items in Stock",
                                    fontSize = if (isNarrowScreen) 11.sp else 12.sp,
                                    color = Color.Black
                                )
                            }
                            val expiringCount = if (items.isNotEmpty()) (items.size / 4).coerceAtLeast(1) else 0
                            if (expiringCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFD7E3FF)
                                ) {
                                    Text(
                                        text = "$expiringCount EXPIRING",
                                        fontSize = if (isNarrowScreen) 7.sp else 8.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF001B3D),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = paddingPx)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isNarrowScreen) 46.dp else 52.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF3EFEF))
                            .border(1.dp, Color(0xFFE6E0E9), CircleShape)
                            .clickable { /* Trigger voice scan */ }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoCamera,
                            contentDescription = "Scan",
                            tint = Color(0xFF49454F),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(20.dp)
                        )
                        Text(
                            text = if (isNarrowScreen) "Scan pantry ingredients..." else "Scan your pantry ingredients...",
                            color = Color(0xFF49454F),
                            fontSize = if (isNarrowScreen) 12.sp else 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Voice command",
                            tint = Color(0xFF6750A4),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Add Available Ingredient",
                                    style = if (isNarrowScreen) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedTextField(
                                        value = nameInput,
                                        onValueChange = { nameInput = it },
                                        label = { Text("Name", fontSize = if (isNarrowScreen) 10.sp else 11.sp) },
                                        modifier = Modifier
                                            .weight(1.4f)
                                            .testTag("ingredient_name_input"),
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                        )
                                    )

                                    OutlinedTextField(
                                        value = qtyInput,
                                        onValueChange = { qtyInput = it },
                                        label = { Text("Qty", fontSize = if (isNarrowScreen) 10.sp else 11.sp) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ingredient_qty_input"),
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                        )
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { galleryLauncher.launch("image/*") },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.PhotoLibrary,
                                            contentDescription = "Choose gallery",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { cameraLauncher.launch() },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.CameraAlt,
                                            contentDescription = "Take snapshot",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    if (selectedImageBitmap != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .background(MaterialTheme.colorScheme.surface, CircleShape)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.CheckCircle,
                                                contentDescription = "Attached",
                                                tint = Color(0xFF4CAF50),
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Attached", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }

                                    Spacer(modifier = Modifier.weight(1f))

                                    Button(
                                        onClick = {
                                            if (nameInput.isNotBlank()) {
                                                val saveUriString = selectedImageUri?.toString() ?: ""
                                                viewModel.addPantryItem(
                                                    name = nameInput.trim(),
                                                    quantity = if (qtyInput.isBlank()) "As needed" else qtyInput.trim(),
                                                    imagePath = if (saveUriString.isNotEmpty()) saveUriString else null
                                                )
                                                nameInput = ""
                                                qtyInput = ""
                                                selectedImageBitmap = null
                                                selectedImageUri = null
                                                focusManager.clearFocus()
                                            }
                                        },
                                        modifier = Modifier
                                            .height(36.dp)
                                            .testTag("add_item_button"),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text("Add", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    if (items.isEmpty()) {
                        item {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Kitchen,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.outline
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "Your pantry is empty",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    } else {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Stored Ingredients (${items.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                TextButton(onClick = { viewModel.clearPantry() }) {
                                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text("Clear All", fontSize = 11.sp)
                                }
                            }
                        }

                        items(items) { item ->
                            PantryListItem(item = item, viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PantryListItem(item: PantryItem, viewModel: PantryChefViewModel) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pantry_item_${item.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    if (!item.imagePath.isNullOrEmpty()) {
                        AsyncImage(
                            model = Uri.parse(item.imagePath),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.RestaurantMenu,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Qty: ${item.quantity}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = { viewModel.deletePantryItem(item) },
                modifier = Modifier
                    .testTag("delete_pantry_item_${item.id}")
                    .size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Remove",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// --- 2. AI GENERATOR SCREEN ---

@Composable
fun ChefScreen(viewModel: PantryChefViewModel, onAvatarClick: () -> Unit = {}) {
    val recipeUiState by viewModel.recipeUiState.collectAsStateWithLifecycle()
    val savedRecipes by viewModel.savedRecipes.collectAsStateWithLifecycle()
    val pantryItems by viewModel.pantryItems.collectAsStateWithLifecycle()

    var preferencesInput by remember { mutableStateOf("") }
    var detailRecipeDialog by remember { mutableStateOf<SavedRecipe?>(null) }
    val context = LocalContext.current

    // --- Dynamic Pantry-Matching Filters State ---
    var activeFilterMode by remember { mutableStateOf("all") } // "all", "ready", "uses_pantry"
    var selectedFilterPantryItems by remember { mutableStateOf(setOf<String>()) }

    // --- FILTER SUGGESTIONS LOGIC ---
    val filteredRecipes = remember(savedRecipes, pantryItems, activeFilterMode, selectedFilterPantryItems) {
        savedRecipes.filter { recipe ->
            val recipeIngredientsList = recipe.ingredients.split(Regex("[,\\n]")).map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            
            val ownedCount = recipeIngredientsList.count { ing ->
                pantryItems.any { pItem ->
                    val pName = pItem.name.lowercase().trim()
                    pName.isNotEmpty() && (ing.contains(pName) || pName.contains(ing))
                }
            }
            val totalCount = recipeIngredientsList.size
            val isFullyMatch = totalCount > 0 && ownedCount == totalCount
            val isPartialMatch = ownedCount > 0

            val matchesMode = when (activeFilterMode) {
                "ready" -> isFullyMatch
                "uses_pantry" -> isPartialMatch
                else -> true
            }

            val matchesSpecificPantryItems = if (selectedFilterPantryItems.isEmpty()) {
                true
            } else {
                selectedFilterPantryItems.any { sItem ->
                    recipeIngredientsList.any { ing ->
                        ing.contains(sItem) || sItem.contains(ing)
                    }
                }
            }

            matchesMode && matchesSpecificPantryItems
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SleekHeader(title = "AI Chef Generator", greeting = "Chef Creator", showAvatar = true, onAvatarClick = onAvatarClick)

        // --- RECOMMENDED HERO RECIPE CARD ---
        val heroTitle = if (savedRecipes.isNotEmpty()) savedRecipes.first().title else "Spicy Garlic Zucchini Stir-fry"
        val heroCals = if (savedRecipes.isNotEmpty()) "${savedRecipes.first().calories} kcal" else "320 kcal"
        val heroDesc = if (savedRecipes.isNotEmpty()) "Uses ingredients you have: ${savedRecipes.first().ingredients.replace("\n", ", ").take(60)}..." else "Uses 5 items from your pantry: Zucchini, Garlic, Soy Sauce, Chili Flakes..."
        val heroTime = if (savedRecipes.isNotEmpty()) "15 MIN" else "12 MIN"
        val heroCategory = if (savedRecipes.isNotEmpty()) "CHEF CHOICE" else "KETO FRIENDLY"

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF201A18)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF201A18).copy(alpha = 0.6f),
                                Color(0xFF14100F)
                            )
                        )
                    )
            ) {
                // Background radial amber blur representing the top-right gold sphere
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = Color(0xFFFFB25A).copy(alpha = 0.15f),
                        radius = 200f,
                        center = Offset(size.width, 0f)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color.White.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = heroTime,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFF00FF00).copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = heroCategory,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF81C784),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = heroTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = heroDesc,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    Button(
                        onClick = {
                            if (savedRecipes.isNotEmpty()) {
                                viewModel.startCooking(savedRecipes.first())
                            } else {
                                Toast.makeText(context, "Please generate or select a custom recipe first!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFD0BCFF),
                            contentColor = Color(0xFF381E72)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "START VOICE COOKING",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            // --- CHEF REQUEST PANEL ---
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Request Recipe Customization",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Pantry items: ${pantryItems.joinToString { it.name }}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    OutlinedTextField(
                        value = preferencesInput,
                        onValueChange = { preferencesInput = it },
                        label = { Text("Preferences (e.g. Vegetarian, Spicy, Under 30 mins)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("preferences_input"),
                        singleLine = true,
                        placeholder = { Text("No dairy, low fat, sweet treat...") }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            if (pantryItems.isEmpty()) {
                                Toast.makeText(context, "Please catalog some pantry items first!", Toast.LENGTH_LONG).show()
                            } else {
                                viewModel.generateRecipe(preferencesInput.trim())
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("generate_recipe_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate Custom Recipe", fontWeight = FontWeight.Bold)
                    }
                }
            }

        // --- RECIPE GENERATION API STATUS STATE ---
        AnimatedContent(targetState = recipeUiState, label = "recipe_state") { state ->
            when (state) {
                is RecipeUiState.Idle -> {}
                is RecipeUiState.Loading -> {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Culinary Chef AI is formulating ingredients...", fontWeight = FontWeight.Medium)
                            Text("Estimating nutritional values and cooking steps...", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                is RecipeUiState.Success -> {
                    val recipe = state.recipe
                    var showFullRecipeDetails by remember { mutableStateOf(true) }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .testTag("success_recipe_card"),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF1FDF3)),
                        border = BorderStroke(1.5.dp, Color(0xFF81C784)),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = "Success",
                                        tint = Color(0xFF2E7D32),
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Text(
                                        text = "Formula Complete!",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF1B5E20)
                                    )
                                }
                                IconButton(onClick = { viewModel.clearRecipeState() }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF2E7D32))
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = recipe.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1B5E20)
                            )

                            Text(
                                text = recipe.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF2E7D32).copy(alpha = 0.9f),
                                modifier = Modifier.padding(vertical = 4.dp)
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            // Stats: Prep Time, Cook Time, Calories, Servings
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFE8F5E9),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("PREP & COOK", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                                        Text("${recipe.prepTimeMinutes + recipe.cookTimeMinutes} min", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1B5E20))
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFE8F5E9),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("CALORIES", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                                        Text("${recipe.calories} kcal", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1B5E20))
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFE8F5E9),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("SERVINGS", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                                        Text("${recipe.servings}", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1B5E20))
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Macros Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Protein: ${recipe.proteinG}g", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF2E7D32))
                                Text("Carbs: ${recipe.carbsG}g", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF2E7D32))
                                Text("Fat: ${recipe.fatG}g", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF2E7D32))
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFC8E6C9)))
                            Spacer(modifier = Modifier.height(8.dp))

                            // Collapse Toggle button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showFullRecipeDetails = !showFullRecipeDetails }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (showFullRecipeDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = Color(0xFF1B5E20),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (showFullRecipeDetails) "Hide Recipe Steps" else "Show Full Recipe Steps & Ingredients",
                                    color = Color(0xFF1B5E20),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }

                            AnimatedVisibility(visible = showFullRecipeDetails) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Spacer(modifier = Modifier.height(8.dp))

                                    // Ingredients List
                                    Text(
                                        text = "Ingredients List",
                                        fontWeight = FontWeight.ExtraBold,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color(0xFF1B5E20)
                                    )
                                    recipe.ingredients.forEach { ing ->
                                        if (ing.isNotBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.Top,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(start = 6.dp)
                                            ) {
                                                Text("•", color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                                                Text(text = ing, fontSize = 13.sp, color = Color(0xFF1B5E20))
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    NutrientEstimationTable(ingredients = recipe.ingredients)

                                    Spacer(modifier = Modifier.height(4.dp))

                                    // Step-by-Step Instructions
                                    Text(
                                        text = "Step-by-step Instructions",
                                        fontWeight = FontWeight.ExtraBold,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color(0xFF1B5E20)
                                    )
                                    recipe.instructions.forEachIndexed { index, step ->
                                        if (step.isNotBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.Top,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                                            ) {
                                                Text(
                                                    text = "${index + 1}.",
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF2E7D32),
                                                    fontSize = 13.sp
                                                )
                                                Text(
                                                    text = step,
                                                    fontSize = 13.sp,
                                                    color = Color(0xFF1B5E20)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // Action buttons
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                viewModel.logNutrition(
                                                    mealName = recipe.title,
                                                    calories = recipe.calories,
                                                    protein = recipe.proteinG.toFloat(),
                                                    carbs = recipe.carbsG.toFloat(),
                                                    fat = recipe.fatG.toFloat()
                                                )
                                                Toast.makeText(context, "Logged ${recipe.title} to daily intake!", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("log_generated_recipe_btn"),
                                            shape = RoundedCornerShape(24.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Restaurant,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Log to Nutrition", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }

                                        Button(
                                            onClick = {
                                                val savedTempRecipe = SavedRecipe(
                                                    title = recipe.title,
                                                    ingredients = recipe.ingredients.joinToString("\n"),
                                                    instructions = recipe.instructions.joinToString("\n"),
                                                    calories = recipe.calories,
                                                    proteinG = recipe.proteinG,
                                                    carbsG = recipe.carbsG,
                                                    fatG = recipe.fatG
                                                )
                                                viewModel.startCooking(savedTempRecipe)
                                                viewModel.clearRecipeState()
                                            },
                                            modifier = Modifier
                                                .weight(1.2f)
                                                .height(48.dp)
                                                .testTag("start_voice_cooking_direct"),
                                            shape = RoundedCornerShape(24.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF2E7D32),
                                                contentColor = Color.White
                                            )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Hearing,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "ASSISTED COOKING",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                is RecipeUiState.Error -> {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(state.message, color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 12.sp)
                                Text("Tip: Enter API Key in standard Secrets UI panel", fontSize = 11.sp, color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.7f))
                            }
                            IconButton(onClick = { viewModel.clearRecipeState() }) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
            }
        }

        // --- INVENTORY-BASED RECIPE FILTER PANEL ---
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .testTag("pantry_recipe_filter_card"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.FilterList,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Filter Suggestions by Pantry",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (activeFilterMode != "all" || selectedFilterPantryItems.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                activeFilterMode = "all"
                                selectedFilterPantryItems = emptySet()
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.height(24.dp).testTag("reset_filters_button")
                        ) {
                            Text("Reset", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "all" to "All Recipes",
                        "ready" to "🍳 Cookable Now",
                        "uses_pantry" to "🥗 Uses Pantry"
                    ).forEach { (mode, label) ->
                        val isSelected = activeFilterMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary 
                                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
                                )
                                .border(
                                    width = 0.5.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { activeFilterMode = mode }
                                .padding(vertical = 6.dp)
                                .testTag("filter_mode_btn_$mode"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (pantryItems.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Must use specific ingredient(s):",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(pantryItems) { item ->
                            val itemLower = item.name.lowercase().trim()
                            val isSelected = selectedFilterPantryItems.contains(itemLower)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.secondaryContainer 
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    )
                                    .border(
                                        width = if (isSelected) 1.dp else 0.5.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        selectedFilterPantryItems = if (isSelected) {
                                            selectedFilterPantryItems - itemLower
                                        } else {
                                            selectedFilterPantryItems + itemLower
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("filter_chip_$itemLower")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.Kitchen,
                                        contentDescription = null,
                                        tint = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = item.name,
                                        fontSize = 9.sp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- SAVED HISTORY SECTION ---
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "My Kitchen Recipe Ledger",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (filteredRecipes.size < savedRecipes.size) {
                    Text(
                        text = "Showing ${filteredRecipes.size} of ${savedRecipes.size} recipes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (savedRecipes.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier.padding(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Recipes Found",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Formulate a custom recipe using the AI generator above, or load recipe suggestions to filter against your pantry.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                val sample1 = SavedRecipe(
                                    title = "Mediterranean Quinoa Bowl",
                                    ingredients = "Quinoa, Avocado, Chicken Breast, Feta Cheese, Cucumbers, Olive Oil",
                                    instructions = "Boil quinoa.\\nGrill chicken breast.\\nAssemble bowl and crumble feta on top.",
                                    calories = 390, proteinG = 26f, carbsG = 42f, fatG = 11f
                                )
                                val sample2 = SavedRecipe(
                                    title = "Garlic Lemon-Butter Salmon",
                                    ingredients = "Salmon Fillet, Butter, Garlic Cloves, Lemon Juice, Asparagus",
                                    instructions = "Melt butter in a skillet.\\nSauté minced garlic.\\nAdd salmon skinless up and cook.",
                                    calories = 480, proteinG = 38f, carbsG = 6f, fatG = 32f
                                )
                                val sample3 = SavedRecipe(
                                    title = "High-Protein Berry Oatmeal",
                                    ingredients = "Rolled Oats, Whey Protein Powder, Fresh Blueberries, Chia Seeds, Cinnamon",
                                    instructions = "Microwave rolled oats with water/milk.\\nWhisk in whey protein powder.\\nTop with blueberries and scatter chia seeds.",
                                    calories = 310, proteinG = 24f, carbsG = 48f, fatG = 5f
                                )
                                val sample4 = SavedRecipe(
                                    title = "Zucchini Noodle Garlic Stir-fry",
                                    ingredients = "Zucchini, Garlic Cloves, Olive Oil, Soy Sauce, Sesame Seeds, Chili Flakes",
                                    instructions = "Spiralize zucchini into noodles.\\nMince garlic.\\nSauté in olive oil then toss with soy sauce, sesame seeds and chili flakes.",
                                    calories = 240, proteinG = 6f, carbsG = 14f, fatG = 18f
                                )
                                val sample5 = SavedRecipe(
                                    title = "Avocado Chicken Breast Salad",
                                    ingredients = "Chicken Breast, Avocado, Olive Oil, Lemon Juice, Spinach, Cucumbers",
                                    instructions = "Grill chicken breast.\\nSlice avocado and cucumbers.\\nAssemble over fresh spinach with olive oil and lemon dressing.",
                                    calories = 420, proteinG = 34f, carbsG = 12f, fatG = 26f
                                )
                                viewModel.insertSavedRecipe(sample1)
                                viewModel.insertSavedRecipe(sample2)
                                viewModel.insertSavedRecipe(sample3)
                                viewModel.insertSavedRecipe(sample4)
                                viewModel.insertSavedRecipe(sample5)
                                Toast.makeText(context, "Seeded 5 delicious starter suggestions!", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("seed_suggestions_chef_btn")
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Load Suggested Recipes")
                        }
                    }
                }
            }
        } else {
            if (filteredRecipes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Filter Matches",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "None of your recipes match the active filters. Try resetting filters or adding more items to your pantry.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredRecipes) { recipe ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { detailRecipeDialog = recipe }
                                .testTag("recipe_card_${recipe.id}"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = recipe.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                Row {
                                    IconButton(
                                        onClick = {
                                            viewModel.logNutrition(
                                                mealName = recipe.title,
                                                calories = recipe.calories,
                                                protein = recipe.proteinG.toFloat(),
                                                carbs = recipe.carbsG.toFloat(),
                                                fat = recipe.fatG.toFloat()
                                            )
                                            Toast.makeText(context, "Logged ${recipe.title} to daily intake!", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(36.dp).testTag("quick_log_recipe_${recipe.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Restaurant,
                                            contentDescription = "Log Meal",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = { viewModel.toggleFavoriteRecipe(recipe) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (recipe.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                            contentDescription = "Favorite",
                                            tint = if (recipe.isFavorite) Color.Red else MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = { viewModel.deleteSavedRecipe(recipe) },
                                        modifier = Modifier.size(36.dp).testTag("delete_recipe_${recipe.id}")
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text("${recipe.calories} kcal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                Text("P: ${recipe.proteinG}g", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("C: ${recipe.carbsG}g", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("F: ${recipe.fatG}g", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }

                            // --- DYNAMIC PANTRY INGREDIENTS STATUS ROW ---
                            val recipeIngredientsList = remember(recipe.ingredients) {
                                recipe.ingredients.split(Regex("[,\\n]")).map { it.trim() }.filter { it.isNotEmpty() }
                            }
                            val ownedIngredients = remember(recipeIngredientsList, pantryItems) {
                                recipeIngredientsList.filter { ing ->
                                    pantryItems.any { pItem ->
                                        val pName = pItem.name.lowercase().trim()
                                        val ingLower = ing.lowercase().trim()
                                        pName.isNotEmpty() && (ingLower.contains(pName) || pName.contains(ingLower))
                                    }
                                }
                            }
                            val missingIngredients = remember(recipeIngredientsList, ownedIngredients) {
                                recipeIngredientsList.filter { it !in ownedIngredients }
                            }

                            val ownedCount = ownedIngredients.size
                            val totalCount = recipeIngredientsList.size

                            if (totalCount > 0) {
                                val pct = ownedCount.toFloat() / totalCount.toFloat()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    if (ownedCount == totalCount) Color(0xFFE8F5E9) else Color(0xFFFFF3E0),
                                                    RoundedCornerShape(4.dp)
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = if (ownedCount == totalCount) "🍳 READY TO COOK" else "🥗 $ownedCount/$totalCount INGREDIENTS OWNED",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (ownedCount == totalCount) Color(0xFF2E7D32) else Color(0xFFE65100)
                                            )
                                        }

                                        if (missingIngredients.isNotEmpty()) {
                                            Text(
                                                text = "Missing: ${missingIngredients.take(2).joinToString { it.split(" ").lastOrNull() ?: it }}",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.outline,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false).padding(start = 8.dp)
                                            )
                                        }
                                    }

                                    LinearProgressIndicator(
                                        progress = { pct },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(CircleShape),
                                        color = if (ownedCount == totalCount) Color(0xFF4CAF50) else Color(0xFFFF9800),
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                }
                            }

                            Text(
                                text = "Tap card to view ingredients and enter voice assistant cooking mode.",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }

        // --- RECIPE DETAIL DIALOG DIALOG ---
        if (detailRecipeDialog != null) {
            val rec = detailRecipeDialog!!
            AlertDialog(
                onDismissRequest = { detailRecipeDialog = null },
                confirmButton = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                viewModel.logNutrition(
                                    mealName = rec.title,
                                    calories = rec.calories,
                                    protein = rec.proteinG,
                                    carbs = rec.carbsG,
                                    fat = rec.fatG
                                )
                                Toast.makeText(context, "Logged ${rec.title} to daily intake!", Toast.LENGTH_SHORT).show()
                                detailRecipeDialog = null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_log_recipe_btn"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.Restaurant, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Log Meal", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                viewModel.startCooking(rec)
                                detailRecipeDialog = null
                            },
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("start_cooking_btn"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2E7D32),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Hearing, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cook", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { detailRecipeDialog = null }) {
                        Text("Close")
                    }
                },
                title = { Text(rec.title, fontWeight = FontWeight.Bold) },
                text = {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 350.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text("Nutrition Information", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text("Calories: ${rec.calories} kcal | Protein: ${rec.proteinG}g | Carbs: ${rec.carbsG}g | Fat: ${rec.fatG}g", fontSize = 12.sp)
                        }

                        item {
                            Text("Ingredients List", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            rec.ingredients.split("\n").forEach { ing ->
                                if (ing.isNotBlank()) {
                                    Text("• $ing", fontSize = 13.sp)
                                }
                            }
                        }

                        item {
                            val ingredientLines = remember(rec.ingredients) {
                                rec.ingredients.split("\n").filter { it.isNotBlank() }
                            }
                            NutrientEstimationTable(ingredients = ingredientLines)
                        }

                        item {
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            Spacer(modifier = Modifier.height(10.dp))
                            
                            IngredientSubstitutionsPanel(
                                recipe = rec,
                                pantryItems = pantryItems,
                                viewModel = viewModel
                            )
                            
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        item {
                            Text("Step-by-step Instructions", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            rec.instructions.split("\n").forEachIndexed { index, step ->
                                if (step.isNotBlank()) {
                                    Text("${index + 1}. $step", fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
                                }
                            }
                        }
                    }
                }
            )
        }
        }
    }
}

// --- 3. MEAL PLANNING SCREEN ---

class DayPlannerInfo(
    val dayName: String,
    val dateString: String,
    val displayDate: String
)

@Composable
fun PlannerScreen(viewModel: PantryChefViewModel, onAvatarClick: () -> Unit = {}) {
    val mealPlanUiState by viewModel.mealPlanUiState.collectAsStateWithLifecycle()
    val localMealPlans by viewModel.mealPlans.collectAsStateWithLifecycle()
    val savedRecipes by viewModel.savedRecipes.collectAsStateWithLifecycle()
    val familyMembers by viewModel.familyMembers.collectAsStateWithLifecycle()

    var restrictions by remember { mutableStateOf("") }
    var preferences by remember { mutableStateOf("") }
    var calorieGoal by remember { mutableStateOf("2000") }

    val context = LocalContext.current

    // Navigation sub-tab state
    var activePlannerMode by remember { mutableStateOf("calendar") } // "calendar" or "upcoming"

    // Drag-and-drop interactions state
    var draggedRecipe by remember { mutableStateOf<SavedRecipe?>(null) }
    var dragStartRootOffset by remember { mutableStateOf(Offset.Zero) }
    var dragCurrentOffset by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }

    // Store target boundaries in parent scope to match dropped location
    val targetBounds = remember { mutableStateMapOf<String, Rect>() }
    var showMealTypeAssignDialog by remember { mutableStateOf<Pair<SavedRecipe, String>?>(null) }
    var selectedMealPlanDetails by remember { mutableStateOf<MealPlan?>(null) }
    var showAddCustomMealDialog by remember { mutableStateOf<DayPlannerInfo?>(null) }

    // 7-day structure aligned to the current week's Monday
    val weekdaysDates = remember {
        val cal = Calendar.getInstance()
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val daysToMonday = if (dayOfWeek == Calendar.SUNDAY) -6 else Calendar.MONDAY - dayOfWeek
        cal.add(Calendar.DAY_OF_YEAR, daysToMonday)
        
        val list = mutableListOf<DayPlannerInfo>()
        val dayFormat = SimpleDateFormat("EEEE", Locale.getDefault())
        val dbFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val displayFormat = SimpleDateFormat("MMM d", Locale.getDefault())
        
        for (i in 0 until 7) {
            list.add(
                DayPlannerInfo(
                    dayName = dayFormat.format(cal.time),
                    dateString = dbFormat.format(cal.time),
                    displayDate = displayFormat.format(cal.time)
                )
            )
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        list
    }

    val fingerPoint = dragStartRootOffset + dragCurrentOffset
    
    // Check if dragging finger is hovering over any day container
    val hoveredDayDateStr = if (isDragging) {
        targetBounds.entries.find { entry ->
            entry.value.contains(fingerPoint)
        }?.key
    } else {
        null
    }

    // Helper to format date string cleanly
    fun formatDisplayDate(dateStr: String): String {
        return try {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(dateStr)
            date?.let { SimpleDateFormat("EEEE, MMM dd", Locale.getDefault()).format(it) } ?: dateStr
        } catch (e: Exception) {
            dateStr
        }
    }

    // Export weekly meal plan summary as a readable text format
    fun exportWeeklyMealPlanSummary(weekdays: List<DayPlannerInfo>, plans: List<MealPlan>): String {
        val sb = java.lang.StringBuilder()
        sb.append("📅 WEEKLY MEAL PLAN SUMMARY 📅\n")
        sb.append("==============================\n\n")

        for (day in weekdays) {
            val dayPlans = plans.filter { it.dateString == day.dateString }
                .sortedWith(compareBy {
                    when (it.mealType.lowercase()) {
                        "breakfast" -> 1
                        "lunch" -> 2
                        "dinner" -> 3
                        "snack" -> 4
                        else -> 5
                    }
                })
            
            sb.append("📍 ${day.dayName} (${day.displayDate}):\n")
            if (dayPlans.isEmpty()) {
                sb.append("   (No meals scheduled)\n")
            } else {
                for (plan in dayPlans) {
                    sb.append("   • ${plan.mealType.uppercase()}: ${plan.recipeTitle}\n")
                    if (plan.recipeIngredients.isNotBlank()) {
                        val ingClean = plan.recipeIngredients.replace("\n", ", ").trim()
                        sb.append("     Ingredients: $ingClean\n")
                    }
                }
            }
            sb.append("\n")
        }
        
        sb.append("Generated by Culinary Architect (Pantry & Meal Planner) ✨")
        return sb.toString()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            SleekHeader(title = "Meal Planner", greeting = "Weekly Cuisine Designer", onAvatarClick = onAvatarClick)

            // SUB TABS SWITCHER
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf("calendar" to "Weekly Calendar", "upcoming" to "Upcoming Meals", "family" to "Family Planner").forEach { (mode, label) ->
                    val isSelected = activePlannerMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { activePlannerMode = mode }
                            .padding(vertical = 8.dp)
                            .testTag("planner_tab_$mode"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (activePlannerMode == "calendar") {
                LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                // --- SECTION 1: REQUEST AI 7-DAY PLAN ---
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_planner_form_card"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "AI Weekly Planner",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = restrictions,
                                onValueChange = { restrictions = it },
                                label = { Text("Diet Restrictions (e.g., Vegan, Low Carb, Halal)") },
                                modifier = Modifier.fillMaxWidth().testTag("dietary_restrictions_input"),
                                singleLine = true
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = preferences,
                                    onValueChange = { preferences = it },
                                    label = { Text("Preferences") },
                                    modifier = Modifier.weight(1.2f).testTag("meal_pref_input"),
                                    singleLine = true
                                )

                                OutlinedTextField(
                                    value = calorieGoal,
                                    onValueChange = { calorieGoal = it },
                                    label = { Text("Daily kcal") },
                                    modifier = Modifier.weight(0.8f).testTag("meal_calorie_input"),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Button(
                                onClick = {
                                    viewModel.generateWeeklyMealPlan(
                                        dietaryRestrictions = restrictions.trim(),
                                        userPreferences = preferences.trim(),
                                        additionalInfo = "Target daily of $calorieGoal calories."
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().testTag("generate_meal_plan_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.DateRange, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Generate 7-Day Plan with AI", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // AI States display
                item {
                    AnimatedContent(targetState = mealPlanUiState, label = "mealplan_state") { state ->
                        when (state) {
                            is MealPlanUiState.Idle -> {}
                            is MealPlanUiState.Loading -> {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(30.dp))
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text("AI is forging customized schedules & shopping lists...", fontWeight = FontWeight.Medium, fontSize = 12.sp)
                                    }
                                }
                            }
                            is MealPlanUiState.Success -> {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF4CAF50))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Plan loaded to calendar timeline!", fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32), fontSize = 11.sp)
                                        }
                                        IconButton(onClick = { viewModel.clearMealPlanState() }) {
                                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF2E7D32))
                                        }
                                    }
                                }
                            }
                            is MealPlanUiState.Error -> {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(state.message, color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // --- SECTION 2: AVAILABLE GENERATED RECIPES ENGINE ---
                item {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = "Available Saved Recipes",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Hold & drag, or tap quick assign button (+)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            if (savedRecipes.isEmpty()) {
                                TextButton(
                                    onClick = {
                                        val sample1 = SavedRecipe(
                                            title = "Mediterranean Quinoa Bowl",
                                            ingredients = "Quinoa, Avocado, Chicken Breast, Feta Cheese, Cucumbers, Olive Oil",
                                            instructions = "Boil quinoa.\\nGrill chicken breast.\\nAssemble bowl and crumble feta on top.",
                                            calories = 390, proteinG = 26f, carbsG = 42f, fatG = 11f
                                        )
                                        val sample2 = SavedRecipe(
                                            title = "Garlic Lemon-Butter Salmon",
                                            ingredients = "Salmon Fillet, Butter, Garlic Cloves, Lemon Juice, Asparagus",
                                            instructions = "Melt butter in a skillet.\\nSauté minced garlic.\\nAdd salmon skinless up and cook.",
                                            calories = 480, proteinG = 38f, carbsG = 6f, fatG = 32f
                                        )
                                        val sample3 = SavedRecipe(
                                            title = "High-Protein Berry Oatmeal",
                                            ingredients = "Rolled Oats, Whey Protein Powder, Fresh Blueberries, Chia Seeds, Cinnamon",
                                            instructions = "Microwave rolled oats with water/milk.\\nWhisk in whey protein powder.\\nTop with blueberries and scatter chia seeds.",
                                            calories = 310, proteinG = 24f, carbsG = 48f, fatG = 5f
                                        )
                                        viewModel.insertSavedRecipe(sample1)
                                        viewModel.insertSavedRecipe(sample2)
                                        viewModel.insertSavedRecipe(sample3)
                                        Toast.makeText(context, "Seeded 3 delicious culinary recipe templates!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.testTag("seed_sample_recipes_planner_btn")
                                ) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Demo Seed Recipes", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (savedRecipes.isEmpty()) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            "No recipes in list. Drag elements require items!",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            "Tap 'Demo Seed Recipes' on the right to start!",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                savedRecipes.forEach { recipe ->
                                    var itemRootOffset by remember { mutableStateOf(Offset.Zero) }
                                    Card(
                                        modifier = Modifier
                                            .width(160.dp)
                                            .onGloballyPositioned { coords ->
                                                itemRootOffset = coords.positionInRoot()
                                            }
                                            .pointerInput(recipe) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = { offset ->
                                                        dragStartRootOffset = itemRootOffset + offset
                                                        dragCurrentOffset = Offset.Zero
                                                        draggedRecipe = recipe
                                                        isDragging = true
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragCurrentOffset += dragAmount
                                                    },
                                                    onDragEnd = {
                                                        isDragging = false
                                                        val finalX = dragStartRootOffset.x + dragCurrentOffset.x
                                                        val finalY = dragStartRootOffset.y + dragCurrentOffset.y
                                                        val dropPoint = Offset(finalX, finalY)
                                                        
                                                        val matchedDay = targetBounds.entries.find { entry ->
                                                            entry.value.contains(dropPoint)
                                                        }?.key
                                                        
                                                        if (matchedDay != null) {
                                                            showMealTypeAssignDialog = Pair(recipe, matchedDay)
                                                        }
                                                        draggedRecipe = null
                                                    },
                                                    onDragCancel = {
                                                        isDragging = false
                                                        draggedRecipe = null
                                                    }
                                                )
                                            }
                                            .testTag("draggable_recipe_${recipe.id}"),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.DragHandle,
                                                        contentDescription = "Drag Handle",
                                                        tint = MaterialTheme.colorScheme.outline,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text(
                                                        "DRAG",
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier
                                                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(4.dp))
                                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }

                                                Spacer(modifier = Modifier.height(4.dp))

                                                Text(
                                                    text = recipe.title,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )

                                                Spacer(modifier = Modifier.height(2.dp))

                                                Text(
                                                    text = "${recipe.calories} kcal | ${recipe.proteinG.toInt()}g P",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.outline
                                                )
                                            }

                                            IconButton(
                                                onClick = {
                                                    showMealTypeAssignDialog = Pair(recipe, weekdaysDates.first().dateString)
                                                },
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .size(32.dp)
                                                    .testTag("quick_assign_btn_${recipe.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Add,
                                                    contentDescription = "Quick Assign to Calendar",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // --- SECTION 3: WEEKLY DROP TARGETS CALENDAR ---
                item {
                    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Weekly Schedule Planner",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Timeline of your planned recipes",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }

                        Button(
                            onClick = {
                                val summary = exportWeeklyMealPlanSummary(weekdaysDates, localMealPlans)
                                clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(summary))
                                Toast.makeText(context, "Copied weekly summary to clipboard!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("export_weekly_plan_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy Summary",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                items(weekdaysDates) { dayInfo ->
                    val dayPlans = localMealPlans.filter { it.dateString == dayInfo.dateString }
                    
                    val isHovered = hoveredDayDateStr == dayInfo.dateString
                    val cardStroke = if (isHovered) {
                        BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
                    } else if (isDragging) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    } else {
                        BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    }
                    val cardBg = if (isHovered) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                val rect = coords.boundsInRoot()
                                targetBounds[dayInfo.dateString] = rect
                            }
                            .testTag("drop_target_${dayInfo.dayName.lowercase()}"),
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        border = cardStroke,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .background(
                                                if (isHovered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                                RoundedCornerShape(8.dp)
                                            )
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = dayInfo.dayName.take(3).uppercase(),
                                            fontWeight = FontWeight.Bold,
                                            color = if (isHovered) Color.White else MaterialTheme.colorScheme.primary,
                                            fontSize = 11.sp
                                        )
                                    }

                                    Column {
                                        Text(
                                            text = dayInfo.dayName,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            text = dayInfo.displayDate,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                    }

                                    // QUICK ADD CUSTOM MEAL BUTTON
                                    IconButton(
                                        onClick = { showAddCustomMealDialog = dayInfo },
                                        modifier = Modifier.size(28.dp).testTag("quick_add_custom_meal_${dayInfo.dayName.lowercase()}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AddCircle,
                                            contentDescription = "Add custom meal",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                if (isDragging) {
                                    Text(
                                        text = "DROP HERE",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = if (isHovered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        modifier = Modifier
                                            .background(if (isHovered) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (dayPlans.isNotEmpty()) {
                                            val totalCals = dayPlans.sumOf {
                                                val match = savedRecipes.find { r -> r.title == it.recipeTitle }
                                                match?.calories ?: 350
                                            }
                                            Text(
                                                text = "${totalCals} kcal",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(
                                            onClick = { showAddCustomMealDialog = dayInfo },
                                            modifier = Modifier.size(32.dp).testTag("add_meal_to_${dayInfo.dayName.lowercase()}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AddCircle,
                                                contentDescription = "Add Meal",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            if (dayPlans.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .background(
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                            RoundedCornerShape(8.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No meals scheduled. Drag recipe here!",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    dayPlans.forEach { plan ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .padding(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { selectedMealPlanDetails = plan }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                                ) {
                                                    Text(
                                                        text = plan.mealType.uppercase(),
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }

                                                Spacer(modifier = Modifier.width(8.dp))

                                                Text(
                                                    text = plan.recipeTitle,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )

                                                if (plan.assignedMembers.isNotBlank()) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(4.dp))
                                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = plan.assignedMembers,
                                                            fontSize = 9.sp,
                                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }

                                            IconButton(
                                                onClick = { viewModel.deleteMealPlan(plan) },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Remove meal",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (activePlannerMode == "upcoming") {
            // "UPCOMING" TAB MODE: CHRONOLOGICAL SCHEDULED MEALS LIST
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "All Scheduled Meals",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Upcoming local storage schedules",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                            
                            Button(
                                onClick = {
                                    val cal = Calendar.getInstance()
                                    val sdfQuick = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                                    showAddCustomMealDialog = DayPlannerInfo(
                                        dayName = SimpleDateFormat("EEEE", Locale.getDefault()).format(cal.time),
                                        dateString = sdfQuick.format(cal.time),
                                        displayDate = SimpleDateFormat("MMM d", Locale.getDefault()).format(cal.time)
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("schedule_meal_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Meal", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                    val upcomingMeals = localMealPlans.filter { it.dateString >= todayStr }
                        .sortedWith(compareBy<MealPlan> { it.dateString }.thenBy { 
                            when(it.mealType.lowercase()) {
                                "breakfast" -> 1
                                "lunch" -> 2
                                "dinner" -> 3
                                "snack" -> 4
                                else -> 5
                            }
                        })

                    if (upcomingMeals.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EventNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "No Upcoming Scheduled Meals",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Schedule a custom meal using the 'Add Meal' button or draft recipes in the Weekly Calendar.",
                                        textAlign = TextAlign.Center,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        }
                    } else {
                        items(upcomingMeals) { plan ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedMealPlanDetails = plan }
                                    .testTag("upcoming_meal_card_${plan.id}"),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .background(
                                                        when {
                                                            plan.mealType.contains("Breakfast", ignoreCase = true) -> Color(0xFFFFF3E0)
                                                            plan.mealType.contains("Lunch", ignoreCase = true) -> Color(0xFFE8F5E9)
                                                            plan.mealType.contains("Dinner", ignoreCase = true) -> Color(0xFFE2F1F8)
                                                            else -> Color(0xFFF3E5F5)
                                                        },
                                                        RoundedCornerShape(6.dp)
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = plan.mealType.uppercase(),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = when {
                                                        plan.mealType.contains("Breakfast", ignoreCase = true) -> Color(0xFFE65100)
                                                        plan.mealType.contains("Lunch", ignoreCase = true) -> Color(0xFF2E7D32)
                                                        plan.mealType.contains("Dinner", ignoreCase = true) -> Color(0xFF1565C0)
                                                        else -> Color(0xFF6A1B9A)
                                                    }
                                                )
                                            }

                                            Text(
                                                text = formatDisplayDate(plan.dateString),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }

                                        IconButton(
                                            onClick = { viewModel.deleteMealPlan(plan) },
                                            modifier = Modifier.size(28.dp).testTag("delete_upcoming_meal_${plan.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Delete meal",
                                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    Text(
                                        text = plan.recipeTitle,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    if (plan.recipeIngredients.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Ingredients: ${plan.recipeIngredients.replace("\n", ", ")}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.outline,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
        } else {
            FamilySharingPlanner(viewModel = viewModel, weekdaysDates = weekdaysDates, savedRecipes = savedRecipes)
        }
    }

        // --- SECTION 4: FLOATING DRAG PREVIEW GHOST ---
        if (isDragging && draggedRecipe != null) {
            val recipe = draggedRecipe!!
            val density = LocalDensity.current
            val previewX = with(density) { (fingerPoint.x - 80.dp.toPx()).toDp() }
            val previewY = with(density) { (fingerPoint.y - 65.dp.toPx()).toDp() }

            Box(
                modifier = Modifier
                    .offset(x = previewX, y = previewY)
                    .width(160.dp)
                    .alpha(0.9f)
                    .shadow(12.dp, RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp))
                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                    .padding(8.dp)
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DragHandle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "PLANNING MEAL",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = recipe.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )

                    Text(
                        text = "${recipe.calories} kcal",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // --- DIALOGS FOR DICTIONARY ASSIGNMENT ---
        if (selectedMealPlanDetails != null) {
            val plan = selectedMealPlanDetails!!
            AlertDialog(
                onDismissRequest = { selectedMealPlanDetails = null },
                title = { Text(plan.recipeTitle, fontWeight = FontWeight.Bold) },
                text = {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 350.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text("Meal Details", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text("Meal Category: ${plan.mealType}", fontSize = 13.sp)
                        }

                        item {
                            Text("Ingredients List", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            val ingredientLines = remember(plan.recipeIngredients) {
                                plan.recipeIngredients.split(Regex("[,\\n]")).map { it.trim() }.filter { it.isNotBlank() }
                            }
                            ingredientLines.forEach { ing ->
                                Text("• $ing", fontSize = 13.sp)
                            }
                        }

                        item {
                            val ingredientLines = remember(plan.recipeIngredients) {
                                plan.recipeIngredients.split(Regex("[,\\n]")).map { it.trim() }.filter { it.isNotBlank() }
                            }
                            NutrientEstimationTable(ingredients = ingredientLines)
                        }

                        if (plan.recipeInstructions.isNotBlank()) {
                            item {
                                Text("Step-by-step Instructions", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                plan.recipeInstructions.split("\n").forEachIndexed { index, step ->
                                    if (step.isNotBlank()) {
                                        Text("${index + 1}. $step", fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val ingredientLines = plan.recipeIngredients.split(Regex("[,\\n]")).map { it.trim() }.filter { it.isNotBlank() }
                                val estimations = NutrientEstimator.estimateRecipeIngredients(ingredientLines)
                                val calories = estimations.sumOf { it.calories }
                                val protein = estimations.sumOf { it.protein.toDouble() }.toFloat()
                                val carbs = estimations.sumOf { it.carbs.toDouble() }.toFloat()
                                val fat = estimations.sumOf { it.fat.toDouble() }.toFloat()

                                viewModel.logNutrition(
                                    mealName = plan.recipeTitle,
                                    calories = calories,
                                    protein = protein,
                                    carbs = carbs,
                                    fat = fat
                                )
                                Toast.makeText(context, "Logged ${plan.recipeTitle} to daily intake!", Toast.LENGTH_SHORT).show()
                                selectedMealPlanDetails = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Log Meal", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                val ingredientLines = plan.recipeIngredients.split(Regex("[,\\n]")).map { it.trim() }.filter { it.isNotBlank() }
                                val estimations = NutrientEstimator.estimateRecipeIngredients(ingredientLines)
                                val calories = estimations.sumOf { it.calories }
                                val protein = estimations.sumOf { it.protein.toDouble() }.toFloat()
                                val carbs = estimations.sumOf { it.carbs.toDouble() }.toFloat()
                                val fat = estimations.sumOf { it.fat.toDouble() }.toFloat()

                                val saved = SavedRecipe(
                                    title = plan.recipeTitle,
                                    ingredients = plan.recipeIngredients.replace(",", "\n"),
                                    instructions = plan.recipeInstructions,
                                    calories = calories,
                                    proteinG = protein,
                                    carbsG = carbs,
                                    fatG = fat
                                )
                                viewModel.startCooking(saved)
                                selectedMealPlanDetails = null
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                        ) {
                            Text("Cook", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { selectedMealPlanDetails = null }) {
                        Text("Close")
                    }
                }
            )
        }

        if (showMealTypeAssignDialog != null) {
            val (recipe, dateStr) = showMealTypeAssignDialog!!
            val dayInfo = weekdaysDates.find { it.dateString == dateStr }
            val dayLabel = dayInfo?.dayName ?: "Selected Day"

            AlertDialog(
                onDismissRequest = { showMealTypeAssignDialog = null },
                title = {
                    Column {
                        Text("Schedule Recipe", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(recipe.title, fontSize = 14.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                text = {
                    Column {
                        Text(
                            text = "Assign this recipe to $dayLabel (${dayInfo?.displayDate ?: ""}):",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))

                        listOf("Breakfast", "Lunch", "Dinner", "Snack").forEach { type ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable {
                                        viewModel.addMealPlan(
                                            MealPlan(
                                                dateString = dateStr,
                                                mealType = type,
                                                recipeTitle = recipe.title,
                                                recipeIngredients = recipe.ingredients,
                                                recipeInstructions = recipe.instructions
                                            )
                                        )
                                        Toast.makeText(context, "Added to $type on $dayLabel!", Toast.LENGTH_SHORT).show()
                                        showMealTypeAssignDialog = null
                                    }
                                    .testTag("assign_meal_${type.lowercase()}_btn"),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = when(type) {
                                            "Breakfast" -> Icons.Default.Kitchen
                                            "Lunch" -> Icons.Default.RestaurantMenu
                                            "Dinner" -> Icons.Default.Restaurant
                                            else -> Icons.Default.AutoAwesome
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(type, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showMealTypeAssignDialog = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showAddCustomMealDialog != null) {
            val dayInfo = showAddCustomMealDialog!!
            var selectedTabTab by remember { mutableStateOf("saved") } // "saved" or "custom"
            var selectedDialogMembers by remember { mutableStateOf(setOf<String>()) }
            
            // For saved recipe selection
            var selectedRecipeIndex by remember { mutableStateOf(0) }
            var selectedMealType by remember { mutableStateOf("Breakfast") }
            
            // For custom recipe fields
            var customMealTitle by remember { mutableStateOf("") }
            var customMealIngredients by remember { mutableStateOf("") }
            var customMealInstructions by remember { mutableStateOf("") }

            AlertDialog(
                onDismissRequest = { showAddCustomMealDialog = null },
                title = {
                    Text(
                        text = "Schedule Meal - ${dayInfo.dayName}",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp)
                    ) {
                        // Selector Row for "Saved" or "Custom"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("saved" to "Saved Recipe", "custom" to "Custom Dish").forEach { (tabId, label) ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(
                                            if (selectedTabTab == tabId) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable { selectedTabTab = tabId }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = if (selectedTabTab == tabId) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Category Selector
                        Text(
                            text = "Meal Category:",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Breakfast", "Lunch", "Dinner", "Snack").forEach { cat ->
                                val isSel = selectedMealType == cat
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .border(
                                            1.dp,
                                            if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .background(
                                            if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { selectedMealType = cat }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = cat,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Dynamic Fields based on Selected Tab
                        if (selectedTabTab == "saved") {
                            if (savedRecipes.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No saved recipes available. Tap 'Demo Seed Recipes' or switch to 'Custom Dish' to schedule meals manually!",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.outline,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Select a Recipe:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                    
                                    LazyColumn(
                                        modifier = Modifier.heightIn(max = 200.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        itemsIndexed(savedRecipes) { idx, rec ->
                                            val isSel = selectedRecipeIndex == idx
                                            Card(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { selectedRecipeIndex = idx },
                                                colors = CardDefaults.cardColors(
                                                    containerColor = if (isSel) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
                                                ),
                                                border = BorderStroke(1.dp, if (isSel) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant)
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp)) {
                                                    Text(rec.title, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                    Text("${rec.calories} kcal | ${rec.proteinG.toInt()}g P | ${rec.carbsG.toInt()}g C", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = customMealTitle,
                                    onValueChange = { customMealTitle = it },
                                    label = { Text("Dish Name (e.g., Avocado Toast)") },
                                    modifier = Modifier.fillMaxWidth().testTag("custom_meal_title_input"),
                                    singleLine = true
                                )

                                OutlinedTextField(
                                    value = customMealIngredients,
                                    onValueChange = { customMealIngredients = it },
                                    label = { Text("Ingredients (one per line, or comma separated)") },
                                    modifier = Modifier.fillMaxWidth().testTag("custom_meal_ing_input"),
                                    placeholder = { Text("e.g. 1 slice Sourdough, 0.5 Avocado, Salt") }
                                )

                                OutlinedTextField(
                                    value = customMealInstructions,
                                    onValueChange = { customMealInstructions = it },
                                    label = { Text("Prep/Cooking Instructions (Optional)") },
                                    modifier = Modifier.fillMaxWidth().testTag("custom_meal_inst_input"),
                                    placeholder = { Text("e.g. Toast bread, mash avocado, spread and season.") }
                                )
                            }
                        }

                        // Choose participating family members (Arrange Together)
                        if (familyMembers.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Who's eating? (Arrange Together):",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(familyMembers) { member ->
                                    val label = "${member.avatarEmoji} ${member.name}"
                                    val isSel = selectedDialogMembers.contains(label)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (isSel) MaterialTheme.colorScheme.secondaryContainer 
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                            )
                                            .border(
                                                width = if (isSel) 1.dp else 0.5.dp,
                                                color = if (isSel) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                selectedDialogMembers = if (isSel) {
                                                    selectedDialogMembers - label
                                                } else {
                                                    selectedDialogMembers + label
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                            .testTag("dlg_chk_partner_${member.name.lowercase()}")
                                    ) {
                                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val partners = if (selectedDialogMembers.isEmpty()) "" else selectedDialogMembers.joinToString(", ")
                            if (selectedTabTab == "saved") {
                                if (savedRecipes.isNotEmpty() && selectedRecipeIndex in savedRecipes.indices) {
                                    val r = savedRecipes[selectedRecipeIndex]
                                    viewModel.addMealPlan(
                                        MealPlan(
                                            dateString = dayInfo.dateString,
                                            mealType = selectedMealType + " (${dayInfo.dayName})",
                                            recipeTitle = r.title,
                                            recipeIngredients = r.ingredients,
                                            recipeInstructions = r.instructions,
                                            assignedMembers = partners
                                        )
                                    )
                                    Toast.makeText(context, "Added ${r.title} to ${selectedMealType}!", Toast.LENGTH_SHORT).show()
                                    showAddCustomMealDialog = null
                                } else {
                                    Toast.makeText(context, "Please select a recipe or add a custom dish!", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                if (customMealTitle.isNotBlank() && customMealIngredients.isNotBlank()) {
                                    viewModel.addMealPlan(
                                        MealPlan(
                                            dateString = dayInfo.dateString,
                                            mealType = selectedMealType + " (${dayInfo.dayName})",
                                            recipeTitle = customMealTitle.trim(),
                                            recipeIngredients = customMealIngredients.trim(),
                                            recipeInstructions = customMealInstructions.trim(),
                                            assignedMembers = partners
                                        )
                                    )
                                    Toast.makeText(context, "Scheduled custom ${customMealTitle.trim()}!", Toast.LENGTH_SHORT).show()
                                    showAddCustomMealDialog = null
                                } else {
                                    Toast.makeText(context, "Please enter both dish name and ingredients list!", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.testTag("submit_manual_schedule_btn")
                    ) {
                        Text("Save & Schedule")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAddCustomMealDialog = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

// --- 4. NUTRITION TRACKER SCREEN ---

@Composable
fun NutritionScreen(viewModel: PantryChefViewModel, onAvatarClick: () -> Unit = {}) {
    val nutritionLogs by viewModel.nutritionLogs.collectAsStateWithLifecycle()

    var foodName by remember { mutableStateOf("") }
    var calsInput by remember { mutableStateOf("") }
    var protInput by remember { mutableStateOf("") }
    var carbsInput by remember { mutableStateOf("") }
    var fatInput by remember { mutableStateOf("") }

    var targetCals by remember { mutableStateOf(2000) }

    val context = LocalContext.current

    // Compute sums for today
    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val todayLogs = nutritionLogs.filter { it.dateString == todayStr }

    val totalCals = todayLogs.sumOf { it.calories }
    val totalProtein = todayLogs.map { it.proteinG }.sum()
    val totalCarbs = todayLogs.map { it.carbsG }.sum()
    val totalFat = todayLogs.map { it.fatG }.sum()

    // Targets
    val targetProtein = 120f
    val targetCarbs = 200f
    val targetFat = 70f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SleekHeader(title = "Nutrition Tracker", greeting = "Log Diary", onAvatarClick = onAvatarClick)
        }

        item {
            // --- STATS MINI GRID ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Card 1: Calories
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFD1D1D1))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "CALORIES",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }
                        Text(
                            text = "$totalCals kcal",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )
                    }
                }

                // Card 2: Grocery Cart size
                val groceryItems by viewModel.groceryItems.collectAsStateWithLifecycle()
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFD1D1D1))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShoppingCart,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "CART",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }
                        Text(
                            text = "${groceryItems.size} Items",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )
                    }
                }
            }
        }

        item {
            RechartsNutritionTrendsDashboard(viewModel, nutritionLogs)
        }

        // --- RADIAL PROGRESS / STATS CARD ---
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Today's Ledger Summary",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Drawing custom circle loader
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(100.dp)
                        ) {
                            val ratio = if (targetCals > 0) totalCals.toFloat() / targetCals.toFloat() else 0f
                            val safeRatio = ratio.coerceAtMost(1f)

                            val strokeColor = MaterialTheme.colorScheme.primary
                            val containerColor = MaterialTheme.colorScheme.outlineVariant

                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawArc(
                                    color = containerColor,
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = 24f)
                                )
                                drawArc(
                                    color = strokeColor,
                                    startAngle = -90f,
                                    sweepAngle = safeRatio * 360f,
                                    useCenter = false,
                                    style = Stroke(width = 24f, cap = StrokeCap.Round)
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$totalCals", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("/ $targetCals", fontSize = 10.sp, color = MaterialTheme.colorScheme.secondary)
                                Text("kcal", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Macro logs
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f).padding(start = 16.dp)
                        ) {
                            ProgressBarWithLabel("Protein", totalProtein, targetProtein)
                            ProgressBarWithLabel("Carbs", totalCarbs, targetCarbs)
                            ProgressBarWithLabel("Fats", totalFat, targetFat)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text("Calories Goal Target: ${targetCals} kcal", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Slider(
                        value = targetCals.toFloat(),
                        onValueChange = { targetCals = it.toInt() },
                        valueRange = 1000f..4000f,
                        steps = 30,
                        modifier = Modifier.testTag("target_calories_slider")
                    )
                }
            }
        }

        // --- INPUT CARD ---
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Manually Record Meal Intake",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = foodName,
                        onValueChange = { foodName = it },
                        label = { Text("Meal / Food Name (e.g. Scrambled eggs)") },
                        modifier = Modifier.fillMaxWidth().testTag("food_name_input"),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = calsInput,
                            onValueChange = { calsInput = it },
                            label = { Text("Calories") },
                            modifier = Modifier.weight(1f).testTag("nutrition_cals_input"),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = protInput,
                            onValueChange = { protInput = it },
                            label = { Text("Protein (g)") },
                            modifier = Modifier.weight(1f).testTag("nutrition_protein_input"),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = carbsInput,
                            onValueChange = { carbsInput = it },
                            label = { Text("Carbs (g)") },
                            modifier = Modifier.weight(1f).testTag("nutrition_carbs_input"),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        OutlinedTextField(
                            value = fatInput,
                            onValueChange = { fatInput = it },
                            label = { Text("Fat (g)") },
                            modifier = Modifier.weight(1f).testTag("nutrition_fat_input"),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = {
                            if (foodName.isBlank() || calsInput.isBlank()) {
                                Toast.makeText(context, "Please enter food name & calories at minimum", Toast.LENGTH_SHORT).show()
                            } else {
                                viewModel.logNutrition(
                                    mealName = foodName.trim(),
                                    calories = calsInput.toIntOrNull() ?: 0,
                                    protein = protInput.toFloatOrNull() ?: 0f,
                                    carbs = carbsInput.toFloatOrNull() ?: 0f,
                                    fat = fatInput.toFloatOrNull() ?: 0f
                                )
                                // Clear input state
                                foodName = ""
                                calsInput = ""
                                protInput = ""
                                carbsInput = ""
                                fatInput = ""
                                Toast.makeText(context, "Meal intake registered!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("add_nutrition_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Intake Ledger Record")
                    }
                }
            }
        }

        // --- CURRENT ENTRIES LIST ---
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Intake Logs (Today)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { viewModel.clearNutritionLogs() }) {
                    Text("Clear All")
                }
            }
        }

        if (todayLogs.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No logs recorded today.", color = MaterialTheme.colorScheme.outline)
                }
            }
        } else {
            items(todayLogs) { log ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(log.mealName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "${log.calories} kcal | Protein: ${log.proteinG}g | Carbs: ${log.carbsG}g | Fat: ${log.fatG}g",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(onClick = { viewModel.deleteNutritionLog(log) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProgressBarWithLabel(label: String, current: Float, target: Float) {
    val progress = if (target > 0) current / target else 0f
    val percentPercentValue = (progress * 100).toInt()

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("$label: ${current.toInt()}g / ${target.toInt()}g", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("$percentPercentValue%", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
        }
        LinearProgressIndicator(
            progress = progress.coerceIn(0f, 1f),
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

// --- 5. GROCERY LIST SCREEN ---

@Composable
fun GroceryScreen(viewModel: PantryChefViewModel, onAvatarClick: () -> Unit = {}) {
    val items by viewModel.groceryItems.collectAsStateWithLifecycle()

    var nameInput by remember { mutableStateOf("") }
    var qtyInput by remember { mutableStateOf("") }

    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SleekHeader(title = "Grocery List", greeting = "Restock Planner", onAvatarClick = onAvatarClick)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            // --- EXPORT TO REMINDERS SHARE BAR ---
            if (items.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(24.dp)
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Export shopping items", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Send lists to Keep, Tasks, Google Sheets, or native Reminders", fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                    }

                    Button(
                        onClick = {
                            val listText = items.joinToString("\n") { item ->
                                val status = if (item.isPurchased) "[x]" else "[ ]"
                                "$status ${item.name} (${item.quantity})"
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TITLE, "My Pantry Grocery List")
                                putExtra(Intent.EXTRA_TEXT, "Pantry Grocery Checklist:\n\n$listText\n\nSent from Pantry Chef.")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Export Grocery List via"))
                        },
                        modifier = Modifier.testTag("export_list_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onPrimaryContainer, contentColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export")
                    }
                }
            }
        }

        // --- NEW GROCERY ITEM ---
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("Insert Shopping Item", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Item Name") },
                        modifier = Modifier.weight(1.5f).testTag("grocery_name_input"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = qtyInput,
                        onValueChange = { qtyInput = it },
                        label = { Text("Qty") },
                        modifier = Modifier.weight(1f).testTag("grocery_qty_input"),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            if (nameInput.isNotBlank()) {
                                viewModel.addGroceryItem(
                                    name = nameInput.trim(),
                                    quantity = if (qtyInput.isBlank()) "As needed" else qtyInput.trim()
                                )
                                nameInput = ""
                                qtyInput = ""
                            } else {
                                Toast.makeText(context, "Ingredient name required!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.testTag("add_grocery_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                    }
                }
            }
        }

        // --- LIST VIEW ---
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Catalog Checklist (${items.size})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Row {
                TextButton(onClick = { viewModel.clearOldPurchasedGroceryItems() }) {
                    Text("Clear Purchased")
                }
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(onClick = { viewModel.clearAllGroceryItems() }) {
                    Text("Clear All")
                }
            }
        }

        if (items.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text("Your shopping planner is empty.", color = MaterialTheme.colorScheme.outline)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(items) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("grocery_card_${item.id}"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = item.isPurchased,
                                    onCheckedChange = { viewModel.toggleGroceryItemPurchased(item) },
                                    modifier = Modifier.testTag("grocery_check_${item.id}")
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = item.name,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyLarge,
                                        textDecoration = if (item.isPurchased) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                                        color = if (item.isPurchased) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text("Qty: ${item.quantity}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }

                            IconButton(onClick = { viewModel.deleteGroceryItem(item) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Item", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

// --- VOICE ACTIVATED HANDS FREE COOKING ASSISTANT SCREEN ---

class WebCookingInterface(
    private val onStepChanged: (Int) -> Unit,
    private val onClose: () -> Unit,
    private val onSpeakIngredients: () -> Unit
) {
    @JavascriptInterface
    fun onStepChanged(index: Int) {
        onStepChanged(index)
    }

    @JavascriptInterface
    fun onClose() {
        onClose()
    }

    @JavascriptInterface
    fun onSpeakIngredients() {
        onSpeakIngredients()
    }
}

@Composable
fun WebSpeechCookingView(
    recipe: SavedRecipe,
    viewModel: PantryChefViewModel,
    onClose: () -> Unit,
    onSwitchToNative: () -> Unit
) {
    val activeIndex by viewModel.activeStepIndex.collectAsStateWithLifecycle()
    val steps = recipe.instructions.split("\n").filter { it.isNotBlank() }
    val stepsSerialized = steps.joinToString(prefix = "[", postfix = "]") { "\"${it.replace("\"", "\\\"").replace("\n", " ").trim()}\"" }

    val htmlData = """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
            <style>
                body {
                    font-family: 'Segoe UI', system-ui, -apple-system, sans-serif;
                    background: linear-gradient(135deg, #152214 0%, #0d120d 100%);
                    color: #fff;
                    margin: 0;
                    padding: 16px;
                    text-align: center;
                    height: 100vh;
                    display: flex;
                    flex-direction: column;
                    justify-content: space-between;
                    box-sizing: border-box;
                }
                .header-area {
                    margin-top: 5px;
                }
                h2 {
                    margin: 0;
                    color: #81C784;
                    font-size: 1.3rem;
                    font-weight: 700;
                    letter-spacing: 0.5px;
                }
                p.recipe-title {
                    font-size: 0.9rem;
                    color: #bbb;
                    margin: 4px 0 0 0;
                }
                .step-container {
                    flex-grow: 1;
                    display: flex;
                    flex-direction: column;
                    justify-content: center;
                    align-items: center;
                    padding: 20px;
                    background: rgba(255, 255, 255, 0.05);
                    border-radius: 20px;
                    border: 1px solid rgba(255, 255, 255, 0.1);
                    margin: 15px 0;
                    box-shadow: 0 10px 30px rgba(0, 0, 0, 0.4);
                }
                .step-number {
                    background-color: #2E7D32;
                    color: #E8F5E9;
                    width: 50px;
                    height: 50px;
                    line-height: 50px;
                    border-radius: 50%;
                    font-weight: 800;
                    font-size: 1.3rem;
                    margin-bottom: 16px;
                    box-shadow: 0 4px 12px rgba(46, 125, 50, 0.4);
                }
                .step-text {
                    font-size: 1.35rem;
                    font-weight: 600;
                    line-height: 1.5;
                    margin-bottom: 16px;
                    color: #ffffff;
                }
                .progress-bar-container {
                    width: 100%;
                    height: 8px;
                    background-color: rgba(255, 255, 255, 0.15);
                    border-radius: 4px;
                    overflow: hidden;
                    margin-top: 10px;
                }
                .progress-bar {
                    height: 100%;
                    width: 0%;
                    background-color: #81C784;
                    box-shadow: 0 0 8px #81C784;
                    transition: width 0.3s ease;
                }
                .controls-card {
                    background: rgba(255, 255, 255, 0.02);
                    border: 1px solid rgba(255, 255, 255, 0.08);
                    border-radius: 16px;
                    padding: 12px;
                    margin-bottom: 12px;
                    box-shadow: 0 4px 15px rgba(0,0,0,0.2);
                }
                .btn-mic {
                    width: 64px;
                    height: 64px;
                    border-radius: 50%;
                    border: none;
                    outline: none;
                    background: #2E7D32;
                    color: white;
                    font-size: 1.8rem;
                    margin-bottom: 8px;
                    cursor: pointer;
                    box-shadow: 0 4px 15px rgba(46, 125, 50, 0.4);
                    display: inline-flex;
                    justify-content: center;
                    align-items: center;
                    transition: all 0.2s cubic-bezier(0.175, 0.885, 0.32, 1.275);
                }
                .btn-mic:active {
                    transform: scale(0.95);
                }
                .btn-mic.listening {
                    background: #e53935 !important;
                    animation: pulse 1.5s infinite;
                    box-shadow: 0 0 20px rgba(229, 57, 53, 0.7);
                }
                @keyframes pulse {
                    0% { transform: scale(1); }
                    50% { transform: scale(1.06); }
                    100% { transform: scale(1); }
                }
                .status-text {
                    font-size: 0.9rem;
                    font-weight: 700;
                    color: #81C784;
                    margin-bottom: 2px;
                }
                .log-text {
                    font-size: 0.75rem;
                    color: rgba(255, 255, 255, 0.65);
                    font-style: italic;
                }
                .nav-buttons {
                    display: flex;
                    justify-content: space-between;
                    gap: 10px;
                    margin-bottom: 5px;
                }
                .nav-btn {
                    flex-grow: 1;
                    padding: 12px;
                    border-radius: 12px;
                    border: none;
                    font-weight: 700;
                    font-size: 0.9rem;
                    background: rgba(255, 255, 255, 0.1);
                    color: white;
                    cursor: pointer;
                    transition: all 0.2s ease;
                }
                .nav-btn:active {
                    background: rgba(255, 255, 255, 0.2);
                }
                .nav-btn.primary {
                    background: #2E7D32;
                    color: #E8F5E9;
                    box-shadow: 0 4px 10px rgba(46, 125, 50, 0.3);
                }
            </style>
        </head>
        <body>
            <div class="header-area">
                <h2>Web Speech Instruction Engine</h2>
                <p class="recipe-title" id="recipe-title-display"></p>
            </div>
            
            <div class="step-container">
                <div class="step-number" id="step-num">1</div>
                <div class="step-text" id="step-desc">Loading instructions...</div>
                
                <div class="progress-bar-container">
                    <div class="progress-bar" id="progress"></div>
                </div>
            </div>

            <div class="controls-card">
                <button class="btn-mic" id="mic-btn" onclick="toggleListening()">🎤</button>
                <div class="status-text" id="status-label">Mic state uninitialized</div>
                <div class="log-text" id="console-log">Connecting Web Speech API...</div>
            </div>

            <div class="nav-buttons">
                <button class="nav-btn" onclick="prevStep()">← Previous</button>
                <button class="nav-btn" onclick="repeatStep()">⟳ Repeat</button>
                <button class="nav-btn primary" onclick="nextStep()">Next →</button>
            </div>

            <script>
                var steps = $stepsSerialized;
                var activeIndex = $activeIndex;
                var recipeTitle = "${recipe.title.replace("\"", "\\\"")}";
                var recognition = null;
                var isListening = false;
                var synthesis = window.speechSynthesis;
                var currentUtterance = null;
                var autoRestart = true;

                document.getElementById('recipe-title-display').innerText = recipeTitle;
                updateUI();
                setupSpeechRecognition();
                
                setTimeout(function() {
                    speakCurrentStep(true);
                    toggleListening();
                }, 1000);

                function updateUI() {
                    if (steps.length === 0) return;
                    document.getElementById('step-num').innerText = (activeIndex + 1);
                    document.getElementById('step-desc').innerText = steps[activeIndex];
                    var ratio = ((activeIndex + 1) / steps.length) * 100;
                    document.getElementById('progress').style.width = ratio + '%';
                    
                    if (window.AndroidInterface && typeof window.AndroidInterface.onStepChanged === 'function') {
                        window.AndroidInterface.onStepChanged(activeIndex);
                    }
                }

                function speakCurrentStep(flush) {
                    if (!synthesis || steps.length === 0) return;
                    
                    if (flush) {
                        synthesis.cancel();
                    }
                    
                    var textToSpeak = "Step " + (activeIndex + 1) + ". " + steps[activeIndex];
                    currentUtterance = new SpeechSynthesisUtterance(textToSpeak);
                    
                    var wasListening = isListening;
                    if (wasListening && recognition) {
                        autoRestart = false;
                        recognition.stop();
                    }
                    
                    currentUtterance.onend = function() {
                        if (wasListening) {
                            autoRestart = true;
                            setTimeout(function() {
                                if (isListening && recognition) {
                                    try { recognition.start(); } catch(e) {}
                                }
                            }, 500);
                        }
                    };

                    currentUtterance.onerror = function() {
                        if (wasListening) {
                            autoRestart = true;
                            setTimeout(function() {
                                if (isListening && recognition) {
                                    try { recognition.start(); } catch(e) {}
                                }
                            }, 500);
                        }
                    };
                    
                    synthesis.speak(currentUtterance);
                }

                function nextStep() {
                    if (activeIndex < steps.length - 1) {
                        activeIndex++;
                        updateUI();
                        speakCurrentStep(true);
                    } else {
                        synthesis.cancel();
                        var endUtter = new SpeechSynthesisUtterance("You have finished the cooking instructions. Bon appétit!");
                        synthesis.speak(endUtter);
                        logMsg("Completed all steps!");
                    }
                }

                function prevStep() {
                    if (activeIndex > 0) {
                        activeIndex--;
                        updateUI();
                        speakCurrentStep(true);
                    }
                }

                function repeatStep() {
                    speakCurrentStep(true);
                }

                function logMsg(msg) {
                    document.getElementById('console-log').innerText = msg;
                }

                function setupSpeechRecognition() {
                    var SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
                    if (!SpeechRecognition) {
                        logMsg("SpeechRecognition API not fully supported. Synthesis still works!");
                        document.getElementById('mic-btn').style.display = 'none';
                        return;
                    }
                    
                    recognition = new SpeechRecognition();
                    recognition.continuous = false;
                    recognition.interimResults = false;
                    recognition.lang = 'en-US';

                    recognition.onstart = function() {
                        isListening = true;
                        document.getElementById('mic-btn').classList.add('listening');
                        document.getElementById('status-label').innerText = "Hands-free listening active...";
                        logMsg("Listening...");
                    };

                    recognition.onerror = function(event) {
                        console.error("Speech recognition error", event.error);
                        if (event.error === 'no-speech') {
                            // silent timeout
                        } else {
                            logMsg("Recognizer: " + event.error);
                        }
                    };

                    recognition.onend = function() {
                        if (isListening && autoRestart) {
                            try {
                                recognition.start();
                            } catch(e) {
                                console.log("Failed to restart automatically", e);
                            }
                        } else if (!isListening) {
                            document.getElementById('mic-btn').classList.remove('listening');
                            document.getElementById('status-label').innerText = "Tap MIC to activate hands-free trigger";
                        }
                    };

                    recognition.onresult = function(event) {
                        var transcript = event.results[0][0].transcript.toLowerCase();
                        logMsg('Heard: "' + transcript + '"');
                        
                        if (transcript.includes('next') || transcript.includes('forward') || transcript.includes('skip') || transcript.includes('go on')) {
                            nextStep();
                        } else if (transcript.includes('previous') || transcript.includes('back') || transcript.includes('prev') || transcript.includes('go back')) {
                            prevStep();
                        } else if (transcript.includes('repeat') || transcript.includes('again') || transcript.includes('read') || transcript.includes('say')) {
                            repeatStep();
                        } else if (transcript.includes('finish') || transcript.includes('stop') || transcript.includes('quit') || transcript.includes('close')) {
                            toggleListening();
                            synthesis.cancel();
                            if (window.AndroidInterface && typeof window.AndroidInterface.onClose === 'function') {
                                window.AndroidInterface.onClose();
                            }
                        } else if (transcript.includes('ingredient')) {
                            if (window.AndroidInterface && typeof window.AndroidInterface.onSpeakIngredients === 'function') {
                                window.AndroidInterface.onSpeakIngredients();
                            }
                        } else {
                            logMsg('Unknown command: "' + transcript + '". Try next, previous, repeat');
                        }
                    };
                    
                    document.getElementById('status-label').innerText = "Hands-free listening active";
                }

                function toggleListening() {
                    if (!recognition) return;
                    if (isListening) {
                        isListening = false;
                        autoRestart = false;
                        recognition.stop();
                        document.getElementById('mic-btn').classList.remove('listening');
                        document.getElementById('status-label').innerText = "Tap MIC to activate hands-free trigger";
                        logMsg("Listening stopped");
                    } else {
                        isListening = true;
                        autoRestart = true;
                        try {
                            recognition.start();
                        } catch(e) {
                            logMsg("Err starting mic: " + e.message);
                        }
                    }
                }
            </script>
        </body>
        </html>
    """.trimIndent()

    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D120D))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.background(Color(0xFF2E7D32), CircleShape)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit cooking assistant", tint = Color.White)
            }

            Button(
                onClick = onSwitchToNative,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Switch to Native Speech", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        AndroidView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onPermissionRequest(request: PermissionRequest) {
                            val micPermission = PermissionRequest.RESOURCE_AUDIO_CAPTURE
                            if (request.resources.contains(micPermission)) {
                                request.grant(arrayOf(micPermission))
                            } else {
                                request.grant(request.resources)
                            }
                        }
                    }
                    addJavascriptInterface(
                        WebCookingInterface(
                            onStepChanged = { idx ->
                                viewModel.setActiveStepIndex(idx)
                            },
                            onClose = {
                                onClose()
                            },
                            onSpeakIngredients = {
                                val list = recipe.ingredients.replace("\n", ", ")
                                viewModel.speak("The ingredients are: $list")
                            }
                        ),
                        "AndroidInterface"
                    )
                    loadDataWithBaseURL("https://localhost", htmlData, "text/html", "UTF-8", null)
                }
            }
        )
    }
}

@Composable
fun CookingModeView(
    viewModel: PantryChefViewModel,
    onListenTrigger: () -> Unit,
    onStopListenTrigger: () -> Unit,
    onClose: () -> Unit
) {
    val activeRecipe by viewModel.activeCookingRecipe.collectAsStateWithLifecycle()
    val activeIndex by viewModel.activeStepIndex.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val voiceStatusMessage by viewModel.voiceStatusMessage.collectAsStateWithLifecycle()

    var activeEngineByWebSpeech by remember { mutableStateOf(true) }

    if (activeRecipe == null) return
    val steps = activeRecipe!!.instructions.split("\n").filter { it.isNotBlank() }

    if (activeEngineByWebSpeech) {
        WebSpeechCookingView(
            recipe = activeRecipe!!,
            viewModel = viewModel,
            onClose = onClose,
            onSwitchToNative = { activeEngineByWebSpeech = false }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // --- TOP EXIT AND PROGRESS ---
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                        .testTag("exit_cooking_mode")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit active cooking screen")
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { activeEngineByWebSpeech = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Use Web Speech Engine", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text("Cooking Assistant ON", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(activeRecipe!!.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                    }
                }
            }

        // --- STEP DISPLAY OR PROGRESS ---
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            if (steps.isEmpty()) {
                Text("No instructions configured.", style = MaterialTheme.typography.titleMedium)
            } else {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${activeIndex + 1}/${steps.size}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        val stepText = steps.getOrNull(activeIndex) ?: "Completed"
                        Text(
                            text = stepText,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().testTag("current_cooking_step")
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        // Linear progress bar representation
                        val ratio = if (steps.isNotEmpty()) (activeIndex + 1).toFloat() / steps.size.toFloat() else 0f
                        LinearProgressIndicator(
                            progress = ratio.coerceIn(0f, 1f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }

        // --- HANDS FREE MICROPHONE CONTROL BOTTONS ---
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    // Micro animation visualizer
                    Surface(
                        modifier = Modifier
                            .size(72.dp)
                            .shadow(if (isListening) 12.dp else 2.dp, CircleShape)
                            .clickable {
                                if (isListening) onStopListenTrigger() else onListenTrigger()
                            }
                            .testTag("microphone_cooking_toggle"),
                        shape = CircleShape,
                        color = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicNone,
                                contentDescription = "Tap to speak cooking instruction",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (isListening) "Listening carefully to your commands..." else "Tap MIC to activate hands-free trigger",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = voiceStatusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp).testTag("voice_status_label")
                )
            }
        }

        // --- MANUAL SLIDE ACTIONS / CONTROLLER AS WELL ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { viewModel.previousStep() },
                enabled = activeIndex > 0,
                modifier = Modifier.weight(1f).padding(end = 8.dp).testTag("manual_pref_step")
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Previous")
            }

            IconButton(
                onClick = { viewModel.repeatStep() },
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                    .testTag("manual_repeat_step")
            ) {
                Icon(Icons.Default.Replay, contentDescription = "Repeat", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Button(
                onClick = { viewModel.nextStep() },
                enabled = activeIndex < steps.size - 1,
                modifier = Modifier.weight(1f).padding(start = 8.dp).testTag("manual_next_step")
            ) {
                Text("Next")
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
        }
    }
}

@Composable
fun RechartsNutritionTrendsDashboard(
    viewModel: PantryChefViewModel,
    nutritionLogs: List<NutritionLog>
) {
    var selectedTab by remember { mutableStateOf("Calories") } // "Calories" or "Macros"
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    val context = LocalContext.current

    // Generate last 7 dates in yyyy-MM-dd format
    val sdf = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
    val displaySdf = remember { SimpleDateFormat("EEE", Locale.getDefault()) } // "Mon", "Tue"
    
    val last7Days = remember(nutritionLogs) {
        val days = mutableListOf<Calendar>()
        for (i in 6 downTo 0) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            days.add(cal)
        }
        days
    }

    val aggregatedData = remember(nutritionLogs, last7Days) {
        last7Days.map { cal ->
            val dateStr = sdf.format(cal.time)
            val dayLabel = displaySdf.format(cal.time)
            val dayLogs = nutritionLogs.filter { it.dateString == dateStr }
            DayAggregate(
                dateStr = dateStr,
                dayLabel = dayLabel,
                calories = dayLogs.sumOf { it.calories },
                protein = dayLogs.map { it.proteinG }.sum(),
                carbs = dayLogs.map { it.carbsG }.sum(),
                fat = dayLogs.map { it.fatG }.sum()
            )
        }
    }

    // Default to the last element (today) if nothing is selected
    val activeIndex = selectedIndex ?: 6
    val activeData = aggregatedData.getOrNull(activeIndex)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("recharts_trend_dashboard_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Nutritional Trend Dashboard",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Interactive visualizer (Recharts native engine)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                
                Icon(
                    imageVector = Icons.Default.TrendingUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Selector Tab Row & Seeding Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Category Tabs (Calories vs Macros)
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(4.dp)
                ) {
                    listOf("Calories", "Macros").forEach { tab ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selectedTab == tab) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { selectedTab = tab }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = tab,
                                color = if (selectedTab == tab) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Simulate historic data
                TextButton(
                    onClick = {
                        val cal = Calendar.getInstance()
                        val sdfSeed = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        
                        // Seed multi-day database logs (6 preceding days)
                        val seedPlans = listOf(
                            listOf(
                                Triple("AI-Gen Oatmeal & Blueberries", 310, Triple(12f, 48f, 6f)),
                                Triple("Herb Chicken Salad", 450, Triple(38f, 10f, 15f))
                            ),
                            listOf(
                                Triple("Keto Avocado Omelette", 480, Triple(26f, 5f, 38f)),
                                Triple("AI-Gen Quinoa Stirfry", 360, Triple(14f, 52f, 11f))
                            ),
                            listOf(
                                Triple("Greek Yogurt Pot", 190, Triple(20f, 8f, 3f)),
                                Triple("AI-Gen Flame-Grilled Salmon", 540, Triple(44f, 12f, 32f))
                            ),
                            listOf(
                                Triple("AI-Gen Vegan Chickpea Salad", 390, Triple(16f, 48f, 12f)),
                                Triple("Almond Butter Banana Shake", 320, Triple(10f, 36f, 14f))
                            ),
                            listOf(
                                Triple("AI-Gen Zucchini Beef Pasta", 510, Triple(36f, 42f, 18f)),
                                Triple("Whey Shake & Berries", 220, Triple(26f, 14f, 2f))
                            ),
                            listOf(
                                Triple("AI-Gen Lemon Asparagus Cod", 340, Triple(32f, 15f, 9f)),
                                Triple("Turkey Mozzarella Panini", 430, Triple(28f, 38f, 14f))
                            )
                        )

                        seedPlans.forEachIndexed { i, meals ->
                            val currentCal = cal.clone() as Calendar
                            currentCal.add(Calendar.DAY_OF_YEAR, -(i + 1))
                            val dateStr = sdfSeed.format(currentCal.time)
                            meals.forEach { meal ->
                                viewModel.logNutritionForDate(
                                    dateString = dateStr,
                                    mealName = meal.first,
                                    calories = meal.second,
                                    protein = meal.third.first,
                                    carbs = meal.third.second,
                                    fat = meal.third.third
                                )
                            }
                        }
                        Toast.makeText(context, "Seeded 7-day culinary log timeline!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("simulate_history_chart_btn")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Auto-Seed History", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Graph visualization scaling calculation
            val maxCal = remember(aggregatedData) {
                val mVal = aggregatedData.maxOfOrNull { it.calories } ?: 0
                if (mVal < 1000) 2000f else (mVal + 400).toFloat()
            }
            val maxMacro = remember(aggregatedData) {
                val mVal = aggregatedData.maxOfOrNull { maxOf(it.protein, it.carbs, it.fat) } ?: 0f
                if (mVal < 50f) 150f else mVal + 30f
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(aggregatedData) {
                             detectTapGestures { offset ->
                                 val canvasWidth = size.width
                                 val startPadding = 42.dp.toPx()
                                 val endPadding = 16.dp.toPx()
                                 val usableWidth = canvasWidth - startPadding - endPadding
                                 val barSpacing = usableWidth / 7f
                                 
                                 val clickedIdx = ((offset.x - startPadding) / barSpacing).toInt()
                                 if (clickedIdx in 0..6) {
                                     selectedIndex = clickedIdx
                                 }
                             }
                        }
                ) {
                    val canvasWidth = size.width
                    val canvasHeight = size.height
                    
                    val startPadding = 42.dp.toPx()
                    val endPadding = 16.dp.toPx()
                    val bottomPadding = 24.dp.toPx()
                    val topPadding = 16.dp.toPx()
                    
                    val usableWidth = canvasWidth - startPadding - endPadding
                    val usableHeight = canvasHeight - topPadding - bottomPadding
                    
                    // Draw horizontal CartesianGrid gridlines like Recharts
                    val gridLinesCount = 4
                    for (i in 0 until gridLinesCount) {
                        val y = topPadding + (usableHeight * i / (gridLinesCount - 1))
                        drawLine(
                            color = Color.LightGray.copy(alpha = 0.4f),
                            start = Offset(startPadding, y),
                            end = Offset(canvasWidth - endPadding, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val barWidthSegments = usableWidth / 7f
                    
                    aggregatedData.forEachIndexed { idx, dayData ->
                        val centerXSegment = startPadding + (idx * barWidthSegments) + (barWidthSegments / 2)
                        
                        if (selectedTab == "Calories") {
                            // Rounded bar for Calories
                            val barValue = dayData.calories.toFloat()
                            val barHeightFraction = (barValue / maxCal).coerceIn(0f, 1f)
                            val barHeight = usableHeight * barHeightFraction
                            val barTop = topPadding + usableHeight - barHeight
                            val finalBarWidth = 20.dp.toPx()
                            
                            val isHighlighted = (idx == activeIndex)
                            val barColor = if (isHighlighted) {
                                Color(0xFF6750A4)
                            } else {
                                Color(0xFF6750A4).copy(alpha = 0.5f)
                            }
                            
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(centerXSegment - finalBarWidth / 2, barTop),
                                size = Size(finalBarWidth, barHeight.coerceAtLeast(4f)),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                        } else {
                            // Rounded bars side-by-side for Macros (Protein, Carbs, Fat)
                            val isHighlighted = (idx == activeIndex)
                            val finalSegmentBarWidth = 6.dp.toPx()
                            val spacing = 2.dp.toPx()
                            
                            // Protein (Green)
                            val pHeightFraction = (dayData.protein / maxMacro).coerceIn(0f, 1f)
                            val pHeight = usableHeight * pHeightFraction
                            val pTop = topPadding + usableHeight - pHeight
                            drawRoundRect(
                                color = if (isHighlighted) Color(0xFF4CAF50) else Color(0xFF4CAF50).copy(alpha = 0.5f),
                                topLeft = Offset(centerXSegment - finalSegmentBarWidth * 1.5f - spacing, pTop),
                                size = Size(finalSegmentBarWidth, pHeight.coerceAtLeast(4f)),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                            
                            // Carbs (Amber)
                            val cHeightFraction = (dayData.carbs / maxMacro).coerceIn(0f, 1f)
                            val cHeight = usableHeight * cHeightFraction
                            val cTop = topPadding + usableHeight - cHeight
                            drawRoundRect(
                                color = if (isHighlighted) Color(0xFFFFB25A) else Color(0xFFFFB25A).copy(alpha = 0.5f),
                                topLeft = Offset(centerXSegment - finalSegmentBarWidth / 2, cTop),
                                size = Size(finalSegmentBarWidth, cHeight.coerceAtLeast(4f)),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                            
                            // Fat (Pink)
                            val fHeightFraction = (dayData.fat / maxMacro).coerceIn(0f, 1f)
                            val fHeight = usableHeight * fHeightFraction
                            val fTop = topPadding + usableHeight - fHeight
                            drawRoundRect(
                                color = if (isHighlighted) Color(0xFFE91E63) else Color(0xFFE91E63).copy(alpha = 0.5f),
                                topLeft = Offset(centerXSegment + finalSegmentBarWidth * 0.5f + spacing, fTop),
                                size = Size(finalSegmentBarWidth, fHeight.coerceAtLeast(4f)),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                        }
                    }

                    // Basline grid stroke
                    drawLine(
                        color = Color.Gray.copy(alpha = 0.8f),
                        start = Offset(startPadding, topPadding + usableHeight),
                        end = Offset(canvasWidth - endPadding, topPadding + usableHeight),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Y Axis Ticks Labels (Native Composables mapped over canvas)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 16.dp, start = 6.dp)
                        .height(140.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    if (selectedTab == "Calories") {
                        Text("${maxCal.toInt()}kcal", fontSize = 8.sp, color = MaterialTheme.colorScheme.outline)
                        Text("${(maxCal * 2 / 3).toInt()}kcal", fontSize = 8.sp, color = MaterialTheme.colorScheme.outline)
                        Text("${(maxCal / 3).toInt()}kcal", fontSize = 8.sp, color = MaterialTheme.colorScheme.outline)
                        Text("0", fontSize = 8.sp, color = MaterialTheme.colorScheme.outline)
                    } else {
                        Text("${maxMacro.toInt()}g", fontSize = 8.sp, color = MaterialTheme.colorScheme.outline)
                        Text("${(maxMacro * 2 / 3).toInt()}g", fontSize = 8.sp, color = MaterialTheme.colorScheme.outline)
                        Text("${(maxMacro / 3).toInt()}g", fontSize = 8.sp, color = MaterialTheme.colorScheme.outline)
                        Text("0", fontSize = 8.sp, color = MaterialTheme.colorScheme.outline)
                    }
                }

                // X Axis day labels
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(start = 42.dp, end = 16.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    aggregatedData.forEachIndexed { idx, dayData ->
                        Text(
                            text = dayData.dayLabel,
                            fontSize = 10.sp,
                            fontWeight = if (idx == activeIndex) FontWeight.Bold else FontWeight.Normal,
                            color = if (idx == activeIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.clickable { selectedIndex = idx }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Hover Tooltip Panel (Recharts interactive card)
            activeData?.let { data ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recharts_tooltip_card"),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Ledger Focus: ${data.dateStr}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "Active Day",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("CALORIES", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${data.calories} kcal", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("PROTEIN", fontSize = 9.sp, color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold)
                                    Text("${data.protein.toInt()}g", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("CARBS", fontSize = 9.sp, color = Color(0xFFFFB25A), fontWeight = FontWeight.Bold)
                                    Text("${data.carbs.toInt()}g", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("FAT", fontSize = 9.sp, color = Color(0xFFE91E63), fontWeight = FontWeight.Bold)
                                    Text("${data.fat.toInt()}g", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Chart Legends
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedTab == "Calories") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF6750A4)))
                        Text("Daily Calories Intake (kcal)", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF4CAF50)))
                        Text("Protein (g)", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFFB25A)))
                        Text("Carbs (g)", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFE91E63)))
                        Text("Fats (g)", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }
}

data class DayAggregate(
    val dateStr: String,
    val dayLabel: String,
    val calories: Int,
    val protein: Float,
    val carbs: Float,
    val fat: Float
)

@Composable
fun NutrientEstimationTable(ingredients: List<String>) {
    val estimations = remember(ingredients) {
        NutrientEstimator.estimateRecipeIngredients(ingredients)
    }

    if (estimations.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Text(
            text = "Estimated Nutrient Breakdown",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Ingredient item", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(2f))
            Text("Cals", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(0.8f))
            Text("P(g)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(0.7f))
            Text("C(g)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(0.7f))
            Text("F(g)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(0.7f))
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)))

        Spacer(modifier = Modifier.height(4.dp))

        // Data Rows
        estimations.forEach { est ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = est.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(2f)
                )
                Text(
                    text = "${est.calories}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.8f)
                )
                Text(
                    text = String.format(Locale.US, "%.1f", est.protein),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.7f)
                )
                Text(
                    text = String.format(Locale.US, "%.1f", est.carbs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.7f)
                )
                Text(
                    text = String.format(Locale.US, "%.1f", est.fat),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.7f)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Totals Row
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))

        Spacer(modifier = Modifier.height(6.dp))

        val totalCals = estimations.sumOf { it.calories }
        val totalPro = estimations.sumOf { it.protein.toDouble() }.toFloat()
        val totalCarbs = estimations.sumOf { it.carbs.toDouble() }.toFloat()
        val totalFat = estimations.sumOf { it.fat.toDouble() }.toFloat()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Estimated Totals", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(2f))
            Text("${totalCals}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(0.8f))
            Text(String.format(Locale.US, "%.1f", totalPro), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(0.7f))
            Text(String.format(Locale.US, "%.1f", totalCarbs), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(0.7f))
            Text(String.format(Locale.US, "%.1f", totalFat), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(0.7f))
        }
    }
}

@Composable
fun FamilySharingPlanner(
    viewModel: PantryChefViewModel,
    weekdaysDates: List<DayPlannerInfo>,
    savedRecipes: List<SavedRecipe>
) {
    val familyMembers by viewModel.familyMembers.collectAsStateWithLifecycle()
    val localMealPlans by viewModel.mealPlans.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current

    // Dialog state for adding family member
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var newMemberName by remember { mutableStateOf("") }
    var newMemberRole by remember { mutableStateOf("Partner") }
    var selectedEmoji by remember { mutableStateOf("👤") }

    // State for arranging a joint meal
    var selectedDayIndex by remember { mutableStateOf(0) }
    var selectRecipeIndex by remember { mutableStateOf(0) }
    var selectedMealType by remember { mutableStateOf("Lunch") }
    var selectedPartners by remember { mutableStateOf(setOf<String>()) }

    val emojis = listOf("👩‍🍳", "👨‍🍳", "👤", "👩", "👨", "👧", "👦", "👴", "👵", "👶", "🐱", "🐶")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 80.dp)
    ) {
        // --- HEADER BANNER ---
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("family_mode_header_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Collaboration Studio 👥",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Add family members, assign culinary responsibilities, and arrange delicious meals together.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    if (familyMembers.isEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { viewModel.seedDefaultFamily() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("seed_family_btn")
                        ) {
                            Text("Fast Seed Household (Mom, Emily, Leo)")
                        }
                    }
                }
            }
        }

        // --- HOUSEHOLD MEMBERS LIST ---
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Household Members (${familyMembers.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Button(
                    onClick = { showAddMemberDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("add_family_member_trigger_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Member", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (familyMembers.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No family members added yet. Add someone or tap the seed button above to start arranging together!",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // We render them as styled cards row or grid
                    familyMembers.forEach { member ->
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("family_member_card_${member.name.lowercase()}"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(
                                        onClick = { viewModel.deleteFamilyMember(member) },
                                        modifier = Modifier.size(20.dp).testTag("delete_member_btn_${member.name.lowercase()}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove member",
                                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                                Text(member.avatarEmoji, fontSize = 28.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = member.name,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = member.role,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- ARRANGE A MEAL TOGETHER WORKSHOP PANEL ---
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("arrange_meal_together_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Arrange a Shared Custom Meal 🍲",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Choose a scheduled day, recipe dish, and select which household partners are eating/preparing it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // 1. SELECT DAY
                    Text("1. Choose Target Day", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(weekdaysDates) { index, day ->
                            val isSelected = selectedDayIndex == index
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .clickable { selectedDayIndex = index }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("family_select_day_$index")
                            ) {
                                Text(
                                    text = day.dayName.take(3) + " " + day.displayDate,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 2. CHOOSE MEAL TYPE & DISH
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("2. Meal Type", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            listOf("Breakfast", "Lunch", "Dinner", "Snack").forEach { type ->
                                val isSelected = selectedMealType == type
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                        .clickable { selectedMealType = type }
                                        .padding(vertical = 4.dp, horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    androidx.compose.material3.RadioButton(
                                        selected = isSelected,
                                        onClick = { selectedMealType = type },
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(type, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text("3. Choose Recipe", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            if (savedRecipes.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        "No recipes saved yet. Create a Dynamic Recipe bowl in Chef workspace first!",
                                        fontSize = 10.sp,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    savedRecipes.take(5).forEachIndexed { rIndex, recipe ->
                                        val isSelected = selectRecipeIndex == rIndex
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                                .clickable { selectRecipeIndex = rIndex }
                                                .padding(vertical = 4.dp, horizontal = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            androidx.compose.material3.RadioButton(
                                                selected = isSelected,
                                                onClick = { selectRecipeIndex = rIndex },
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = recipe.title,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 3. SELECT PARTNERS
                    Text("4. Who is Arranging this Meal?", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    if (familyMembers.isEmpty()) {
                        Text(
                            "Add household members above to assign to this meal.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.outline
                        )
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(familyMembers) { member ->
                                val label = "${member.avatarEmoji} ${member.name}"
                                val isSelected = selectedPartners.contains(label)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                        .border(
                                            width = if (isSelected) 1.dp else 0.5.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            selectedPartners = if (isSelected) {
                                                selectedPartners - label
                                            } else {
                                                selectedPartners + label
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("chk_partner_${member.name.lowercase()}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.Person,
                                            contentDescription = null,
                                            tint = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(label, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // 4. SUBMIT
                    Button(
                        onClick = {
                            if (savedRecipes.isEmpty()) {
                                Toast.makeText(context, "Please save some recipe templates in Chef tab first!", Toast.LENGTH_LONG).show()
                                return@Button
                            }
                            if (selectRecipeIndex !in savedRecipes.indices) {
                                selectRecipeIndex = 0
                            }
                            val r = savedRecipes[selectRecipeIndex]
                            val targetDay = weekdaysDates[selectedDayIndex]
                            
                            val partStr = if (selectedPartners.isEmpty()) "Everyone" else selectedPartners.joinToString(", ")

                            viewModel.addMealPlan(
                                MealPlan(
                                    dateString = targetDay.dateString,
                                    mealType = selectedMealType + " (${targetDay.dayName})",
                                    recipeTitle = r.title,
                                    recipeIngredients = r.ingredients,
                                    recipeInstructions = r.instructions,
                                    assignedMembers = partStr
                                )
                            )
                            Toast.makeText(context, "Successfully arranged shared $selectedMealType together!", Toast.LENGTH_SHORT).show()
                            selectedPartners = emptySet()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("submit_arrange_meal_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Joint Meal Arrangement", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // --- ACTIVE TEAM SCHEDULE FEED ---
        item {
            Text(
                text = "Arranged Joint Schedule Feed 🗓️",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        val sharedPlans = localMealPlans.filter { it.assignedMembers.isNotBlank() }
        if (sharedPlans.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No arranged mutual meals yet. Try scheduling one above!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(sharedPlans) { plan ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = plan.mealType.uppercase(),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = plan.dateString,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.outline,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = plan.recipeTitle,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Group,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Arranged for: ${plan.assignedMembers}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        IconButton(
                            onClick = { viewModel.deleteMealPlan(plan) },
                            modifier = Modifier.size(36.dp).testTag("delete_shared_meal_btn_${plan.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // --- DIALOG FOR ADDING FAMILY MEMBER ---
    if (showAddMemberDialog) {
        AlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            title = { Text("Add Household Partner", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newMemberName,
                        onValueChange = { newMemberName = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("add_member_name_input")
                    )

                    OutlinedTextField(
                        value = newMemberRole,
                        onValueChange = { newMemberRole = it },
                        label = { Text("Role (e.g. Spouse / Brother)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("add_member_role_input")
                    )

                    Text("Select Avatar Emoji:", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        emojis.forEach { emoji ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (selectedEmoji == emoji) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                    .clickable { selectedEmoji = emoji }
                                    .testTag("emoji_btn_$emoji"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(emoji, fontSize = 16.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newMemberName.isNotBlank()) {
                            viewModel.addFamilyMember(
                                newMemberName.trim(),
                                newMemberRole.trim(),
                                selectedEmoji
                            )
                            Toast.makeText(context, "Added ${newMemberName.trim()}!", Toast.LENGTH_SHORT).show()
                            newMemberName = ""
                            newMemberRole = "Partner"
                            showAddMemberDialog = false
                        } else {
                            Toast.makeText(context, "Please enter a name", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.testTag("add_member_submit_btn")
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemberDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

// --- INGREDIENT SUBSTITUTIONS COMPOSABLE PANEL ---

@Composable
fun IngredientSubstitutionsPanel(
    recipe: SavedRecipe,
    pantryItems: List<PantryItem>,
    viewModel: PantryChefViewModel
) {
    var dietaryRestrictionsInput by remember { mutableStateOf("") }
    val substitutionState by viewModel.substitutionState.collectAsStateWithLifecycle()

    val ingredientLines = remember(recipe.ingredients) {
        recipe.ingredients.split("\n").filter { it.isNotBlank() }
    }

    // Determine missing ingredients elegantly
    val missingIngredients = remember(ingredientLines, pantryItems) {
        ingredientLines.filter { ingLine ->
            val lineLower = ingLine.lowercase(Locale.getDefault())
            if (pantryItems.isEmpty()) {
                true
            } else {
                !pantryItems.any { pantryItem ->
                    val pantryLower = pantryItem.name.lowercase(Locale.getDefault()).trim()
                    pantryLower.isNotEmpty() && (lineLower.contains(pantryLower) || pantryLower.contains(lineLower))
                }
            }
        }.map { line ->
            var clean = line.trim()
            val wordsToDrop = listOf("cup", "cups", "tablespoon", "tablespoons", "tsp", "tbsp", "ounce", "ounces", "g ", "ml", "gram", "grams", "pound", "pounds", "clove", "cloves", "can", "cans", "pinch", "pinches", "of ", "sliced", "chopped", "diced", "ground")
            wordsToDrop.forEach { word ->
                clean = clean.replace(word, "", ignoreCase = true)
            }
            clean.replace(Regex("[0-9\\s/½⅓¼¾]"), "").trim()
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }.filter { it.length > 1 }.distinct()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .padding(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.Autorenew,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Smart Substitutions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Present missing items or clear confirmation
        if (missingIngredients.isNotEmpty()) {
            Text(
                text = "Missing from Pantry (${missingIngredients.size}):",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                missingIngredients.forEach { item ->
                    AssistChip(
                        onClick = {},
                        label = { Text(item, fontSize = 11.sp, color = MaterialTheme.colorScheme.onErrorContainer) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
                        ),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("pantry_missing_badge")
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("All recipe ingredients are available in your pantry!", fontSize = 11.sp, color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                }
            }
        }

        // Dietary Restriction input field
        OutlinedTextField(
            value = dietaryRestrictionsInput,
            onValueChange = { dietaryRestrictionsInput = it },
            label = { Text("Include Dietary Restrictions (e.g. Vegan, Gluten-Free)", fontSize = 11.sp) },
            placeholder = { Text("Vegan, Keto, Lactose-Free, Nut-Free...", fontSize = 11.sp) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("substitution_restrictions_input"),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
            )
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Interactive action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    viewModel.getSubstitutions(
                        recipeTitle = recipe.title,
                        ingredients = ingredientLines,
                        dietaryRestrictions = dietaryRestrictionsInput,
                        missingIngredients = missingIngredients
                    )
                },
                modifier = Modifier
                    .weight(1.5f)
                    .testTag("substitution_generate_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Get AI Substitutes", fontSize = 11.sp)
            }

            if (substitutionState !is SubstitutionUiState.Idle) {
                OutlinedButton(
                    onClick = { viewModel.clearSubstitutionState() },
                    modifier = Modifier
                        .weight(0.8f)
                        .testTag("substitution_clear_button")
                ) {
                    Text("Reset", fontSize = 11.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // State machine matching UI
        Crossfade(targetState = substitutionState) { state ->
            when (state) {
                is SubstitutionUiState.Idle -> {
                    // Pre-render local replacements for instant offline helper
                    val localSuggestions = remember(missingIngredients, dietaryRestrictionsInput) {
                        val list = mutableListOf<Pair<String, List<String>>>()
                        missingIngredients.forEach { item ->
                            val subs = getLocalSubstitutionsFor(item, dietaryRestrictionsInput)
                            if (subs.isNotEmpty()) {
                                list.add(item to subs)
                            }
                        }
                        if (list.isEmpty() && dietaryRestrictionsInput.isNotBlank()) {
                            ingredientLines.map { line ->
                                line.split(" ").firstOrNull { it.length > 3 } ?: ""
                            }.filter { it.isNotBlank() }.forEach { rawItem ->
                                val subs = getLocalSubstitutionsFor(rawItem, dietaryRestrictionsInput)
                                if (subs.isNotEmpty()) {
                                    list.add(rawItem to subs)
                                }
                            }
                        }
                        list
                    }

                    if (localSuggestions.isNotEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "💡 Quick Local Recommendations:",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            localSuggestions.forEach { (item, subs) ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("substitution_item_card")
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = "Ingredient: $item",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Suggested substitutes: ${subs.joinToString(" or ")}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Provide your dietary preference above or tap 'Get AI Substitutes' for custom Private Chef recommendations.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                        )
                    }
                }
                is SubstitutionUiState.Loading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Chef Gemini is analyzing alternatives...", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                    }
                }
                is SubstitutionUiState.Success -> {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Celebration, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Private Chef Recommendations:",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            val formattedText = remember(state.suggestions) {
                                state.suggestions.replace("•", "⭐")
                            }
                            Text(
                                text = formattedText,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("substitution_gemini_response_text")
                            )
                        }
                    }
                }
                is SubstitutionUiState.Error -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = state.message, fontSize = 11.sp, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }
        }
    }
}

fun getLocalSubstitutionsFor(ingredient: String, dietaryRestrictions: String): List<String> {
    val lower = ingredient.lowercase(Locale.getDefault())
    val diet = dietaryRestrictions.lowercase(Locale.getDefault())
    val subs = mutableListOf<String>()

    // Check dietary exclusions first
    if (diet.contains("vegan") || diet.contains("plant-based")) {
        if (lower.contains("milk")) subs.add("Oat milk, Soy milk, or Almond milk")
        if (lower.contains("butter")) subs.add("Coconut oil or Vegan spreads")
        if (lower.contains("egg")) subs.add("Flaxseed meal with water, or Applesauce")
        if (lower.contains("cheese")) subs.add("Nutritional yeast or Cashew cheese")
        if (lower.contains("honey")) subs.add("Maple syrup or Agave nectar")
        if (lower.contains("beef") || lower.contains("meat")) subs.add("Portobello mushrooms, Lentils, or Tempeh")
        if (lower.contains("chicken")) subs.add("Extra-firm Tofu or Chickpeas")
        if (lower.contains("pork")) subs.add("Jackfruit or King oyster mushrooms")
    }
    if (diet.contains("lactose") || diet.contains("dairy")) {
        if (lower.contains("milk")) subs.add("Lactose-free milk, Almond milk, or Oat milk")
        if (lower.contains("butter")) subs.add("Ghee or Vegan butter")
        if (lower.contains("cheese")) subs.add("Lactose-free cheese shreds or nutritional yeast")
        if (lower.contains("cream")) subs.add("Coconut cream")
        if (lower.contains("yogurt")) subs.add("Coconut yogurt or Lactose-free yogurt")
    }
    if (diet.contains("gluten") || diet.contains("celiac") || diet.contains("wheat")) {
        if (lower.contains("flour")) subs.add("Gluten-free 1-to-1 baking flour or Almond flour")
        if (lower.contains("bread")) subs.add("Gluten-free bread slices or Lettuce wraps")
        if (lower.contains("pasta")) subs.add("Zucchini spiral noodles, Brown rice pasta, or Chickpea pasta")
        if (lower.contains("soy sauce")) subs.add("Gluten-free Tamari or Coconut aminos")
    }
    if (diet.contains("nut") || diet.contains("peanut")) {
        if (lower.contains("peanut") || lower.contains("almond") || lower.contains("cashew") || lower.contains("walnut")) {
            subs.add("Toasted sunflower seeds or Pumpkin seeds")
        }
    }

    // Generic kitchen pantry substitutions
    if (subs.isEmpty()) {
        if (lower.contains("milk")) subs.add("Water with tablespoon of butter, or Almond milk")
        else if (lower.contains("butter")) subs.add("Coconut oil, Olive oil, or Margarine")
        else if (lower.contains("egg")) subs.add("Carbonated water, Applesauce, or Yogurt")
        else if (lower.contains("heavy cream")) subs.add("Whole milk mixed with melted butter")
        else if (lower.contains("sour cream")) subs.add("Greek yogurt")
        else if (lower.contains("lemon juice")) subs.add("Lime juice or Apple cider vinegar")
        else if (lower.contains("soy sauce")) subs.add("Worcestershire sauce or Tamari")
        else if (lower.contains("honey")) subs.add("Maple syrup, Brown sugar syrup, or Agave")
        else if (lower.contains("garlic")) subs.add("Garlic powder or Chives")
        else if (lower.contains("onion")) subs.add("Onion powder or Shallots")
        else if (lower.contains("broth") || lower.contains("stock")) subs.add("Water with seasoned bouillon cube")
        else if (lower.contains("sugar")) subs.add("Honey, Maple syrup, or Stevia")
    }

    return subs
}
