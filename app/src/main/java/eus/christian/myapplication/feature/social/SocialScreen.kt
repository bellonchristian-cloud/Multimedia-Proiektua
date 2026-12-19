package eus.christian.myapplication.feature.social

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import eus.christian.myapplication.core.designsystem.components.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import eus.christian.myapplication.core.designsystem.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.CircularIconButton
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.components.SelectableSettingRow
import eus.christian.myapplication.core.designsystem.components.ToggleSettingRow
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.data.remote.PublicStats
import eus.christian.myapplication.data.remote.SocialPost
import eus.christian.myapplication.data.remote.SocialPostKind
import eus.christian.myapplication.data.remote.SocialProfile
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import eus.christian.myapplication.feature.common.BackHeader
import eus.christian.myapplication.feature.common.ConfirmDialog
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SocialScreen(
    onBack: () -> Unit,
    viewModel: SocialViewModel = hiltViewModel(),
) {
    val colors = LocalExtendedColors.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf("login") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var showEditProfile by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showStatusDialog by remember { mutableStateOf(false) }
    var showPrDialog by remember { mutableStateOf(false) }
    var showRoutineDialog by remember { mutableStateOf(false) }
    var showStatsDialog by remember { mutableStateOf(false) }
    var postPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedAuthor by remember { mutableStateOf<SocialProfile?>(null) }
    var authorOptionsPost by remember { mutableStateOf<SocialPost?>(null) }
    var deletePostTarget by remember { mutableStateOf<SocialPost?>(null) }
    var expandedPhotoUrl by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.uploadAvatar(uri)
    }
    val postPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) postPhotoUri = uri
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        BackHeader(title = stringResource(R.string.social_title), onBack = onBack)
        Spacer(Modifier.height(14.dp))

        when {
            !state.configured -> EmberCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SectionLabel(stringResource(R.string.social_section))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.social_not_configured),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }

            state.loading -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.accent)
            }

            !state.signedIn -> {
                EmberCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SectionLabel(stringResource(R.string.social_section))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.social_intro),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == "login",
                        onClick = { mode = "login"; viewModel.clearMessages() },
                        label = { Text(stringResource(R.string.social_login)) },
                    )
                    FilterChip(
                        selected = mode == "register",
                        onClick = { mode = "register"; viewModel.clearMessages() },
                        label = { Text(stringResource(R.string.social_register)) },
                    )
                }
                Spacer(Modifier.height(10.dp))
                PillButton(
                    text = stringResource(R.string.social_google),
                    onClick = { viewModel.signInWithGoogle() },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.social_or_email),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(R.string.social_email)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.social_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (mode == "register") {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(stringResource(R.string.social_username)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text(stringResource(R.string.social_display_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(14.dp))
                PillButton(
                    text = stringResource(if (mode == "login") R.string.social_login else R.string.social_register),
                    onClick = {
                        if (mode == "login") viewModel.signIn(email, password)
                        else viewModel.signUp(email, password, username, displayName)
                    },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (mode == "login") {
                    TextButton(
                        onClick = { viewModel.resetPassword(email) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.social_forgot_password))
                    }
                }
            }

            else -> {
                val profile = state.profile
                EmberCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(colors.mutedFill),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!profile?.avatarUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = profile?.avatarUrl,
                                        contentDescription = stringResource(R.string.social_avatar),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(72.dp),
                                    )
                                } else {
                                    Text(
                                        text = (profile?.displayName ?: "?").take(1).uppercase(),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = colors.textSecondary,
                                    )
                                }
                            }
                            Spacer(Modifier.size(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = profile?.displayName ?: stringResource(R.string.social_profile),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = "@${profile?.username.orEmpty()}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                )
                                if (!profile?.bio.isNullOrBlank()) {
                                    Text(
                                        text = profile?.bio.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                            }
                        }
                        profile?.stats?.let { stats ->
                            Spacer(Modifier.height(10.dp))
                            StatsSummary(stats)
                        }
                        Spacer(Modifier.height(6.dp))
                        ToggleSettingRow(
                            title = stringResource(R.string.social_auto_stats),
                            subtitle = stringResource(R.string.social_auto_stats_subtitle),
                            checked = state.autoPublicStats,
                            onCheckedChange = viewModel::setAutoPublicStats,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) { Text(stringResource(R.string.social_change_photo)) }
                            TextButton(onClick = { showEditProfile = true }) {
                                Text(stringResource(R.string.social_edit_profile))
                            }
                            TextButton(onClick = { viewModel.signOut() }) {
                                Text(stringResource(R.string.social_logout))
                            }
                        }
                        TextButton(onClick = { showDeleteConfirm = true }) {
                            Text(stringResource(R.string.social_delete_account), color = colors.danger)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                SectionLabel(stringResource(R.string.social_compose_title))
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { showStatusDialog = true }) { Text(stringResource(R.string.social_compose_status)) }
                    TextButton(onClick = { showPrDialog = true }) { Text(stringResource(R.string.social_compose_pr)) }
                    TextButton(onClick = { showRoutineDialog = true }) { Text(stringResource(R.string.social_compose_routine)) }
                    TextButton(onClick = {
                        postPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text(stringResource(R.string.social_compose_photo)) }
                    TextButton(onClick = { showStatsDialog = true }) { Text(stringResource(R.string.social_compose_stats)) }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionLabel(stringResource(R.string.social_feed_title))
                    TextButton(onClick = { viewModel.loadFeed() }) {
                        Text(stringResource(R.string.social_feed_refresh))
                    }
                }
                if (state.feedLoading) {
                    Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp)
                    }
                } else if (state.feed.isEmpty()) {
                    EmberCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.social_feed_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        state.feed.forEach { post ->
                            PostCard(
                                post = post,
                                onAuthorClick = { authorOptionsPost = post },
                                onPhotoClick = { url -> expandedPhotoUrl = url },
                            )
                        }
                    }
                }
            }
        }

        if (state.error != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = state.error ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.danger,
            )
        }
        if (state.info != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = state.info ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.sage,
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showEditProfile) {
        EditProfileDialog(
            initialUsername = state.profile?.username.orEmpty(),
            initialDisplayName = state.profile?.displayName.orEmpty(),
            initialBio = state.profile?.bio.orEmpty(),
            onDismiss = { showEditProfile = false },
            onConfirm = { username, displayName, bio ->
                viewModel.updateProfile(username, displayName, bio)
                showEditProfile = false
            },
        )
    }
    if (showDeleteConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.social_delete_account),
            message = stringResource(R.string.social_delete_confirm),
            confirmLabel = stringResource(R.string.social_delete_account),
            onConfirm = { viewModel.deleteAccount() },
            onDismiss = { showDeleteConfirm = false },
        )
    }
    if (showStatusDialog) {
        StatusPostDialog(
            onDismiss = { showStatusDialog = false },
            onPublish = { title, body ->
                viewModel.publishStatus(title, body)
                showStatusDialog = false
            },
        )
    }
    if (showPrDialog) {
        PrPostDialog(
            prs = state.localPrs,
            onDismiss = { showPrDialog = false },
            onPublish = { pr, note ->
                viewModel.publishPr(pr, note)
                showPrDialog = false
            },
        )
    }
    if (showRoutineDialog) {
        RoutinePostDialog(
            routines = state.shareablePlans,
            onDismiss = { showRoutineDialog = false },
            onPublish = { routine, note ->
                viewModel.publishRoutine(routine, note)
                showRoutineDialog = false
            },
        )
    }
    if (showStatsDialog) {
        NoteDialog(
            title = stringResource(R.string.social_compose_stats),
            label = stringResource(R.string.social_post_note_label),
            onDismiss = { showStatsDialog = false },
            onPublish = { note ->
                viewModel.publishStats(note)
                showStatsDialog = false
            },
        )
    }
    postPhotoUri?.let { uri ->
        PhotoPostDialog(
            uri = uri,
            onDismiss = { postPhotoUri = null },
            onPublish = { caption ->
                viewModel.publishPhoto(uri, caption)
                postPhotoUri = null
            },
        )
    }
    selectedAuthor?.let { author ->
        AuthorProfileDialog(profile = author, onDismiss = { selectedAuthor = null })
    }
    authorOptionsPost?.let { post ->
        val ownPost = post.authorId == state.profile?.id
        AlertDialog(
            onDismissRequest = { authorOptionsPost = null },
            title = { Text("@${post.author?.username ?: post.authorId.take(8)}") },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            selectedAuthor = post.author
                            authorOptionsPost = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.social_view_profile)) }
                    if (ownPost) {
                        TextButton(
                            onClick = {
                                deletePostTarget = post
                                authorOptionsPost = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.social_delete_post), color = colors.danger)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { authorOptionsPost = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
    deletePostTarget?.let { post ->
        ConfirmDialog(
            title = stringResource(R.string.social_delete_post),
            message = stringResource(R.string.social_delete_post_confirm),
            confirmLabel = stringResource(R.string.social_delete_post),
            onConfirm = { viewModel.deletePost(post) },
            onDismiss = { deletePostTarget = null },
        )
    }
    expandedPhotoUrl?.let { url ->
        Dialog(
            onDismissRequest = { expandedPhotoUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = url,
                    contentDescription = stringResource(R.string.social_photo_open),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                )
                Box(modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                    CircularIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.common_close),
                        onClick = { expandedPhotoUrl = null },
                        filled = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun AdaptivePhoto(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalExtendedColors.current
    var aspect by remember(model) { mutableStateOf<Float?>(null) }
    val containerModifier = if (aspect != null) {
        Modifier.aspectRatio(aspect!!.coerceIn(0.72f, 1.95f))
    } else {
        Modifier.height(220.dp)
    }
    Box(
        modifier = modifier
            .then(containerModifier)
            .clip(RoundedCornerShape(18.dp))
            .background(colors.bgRaised)
            .then(
                if (onClick != null) {
                    Modifier.feedbackClick(onClick = onClick)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            onSuccess = { state ->
                val intrinsic = state.painter.intrinsicSize
                if (intrinsic.width > 0f && intrinsic.height > 0f) {
                    aspect = intrinsic.width / intrinsic.height
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun StatsSummary(stats: PublicStats) {
    val colors = LocalExtendedColors.current
    Text(
        text = stringResource(R.string.social_stats_line) + ": " +
            stringResource(R.string.social_stat_workouts, stats.workouts) + " · " +
            stringResource(R.string.social_stat_prs, stats.prs) + " · " +
            stringResource(R.string.social_stat_volume, stats.volumeKg.toInt()) + " kg · " +
            stringResource(R.string.social_stat_monthly_volume, stats.monthlyVolumeKg.toInt()) + " · " +
            stringResource(R.string.social_stat_streak, stats.streak),
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
    )
}

@Composable
private fun PostCard(
    post: SocialPost,
    onAuthorClick: () -> Unit,
    onPhotoClick: (String) -> Unit,
) {
    val colors = LocalExtendedColors.current
    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .feedbackClick(enabled = post.author != null, onClick = onAuthorClick),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.mutedFill),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!post.author?.avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = post.author?.avatarUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(40.dp),
                        )
                    } else {
                        Text(
                            text = (post.author?.displayName ?: "?").take(1).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.size(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = post.author?.displayName ?: post.author?.username ?: "—",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "@${post.author?.username.orEmpty()} · ${post.createdAt?.replace('T', ' ')?.take(16).orEmpty()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                    )
                }
                Text(
                    text = stringResource(kindLabel(post.kind)),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accent,
                )
            }
            Spacer(Modifier.height(8.dp))
            if (!post.title.isNullOrBlank()) {
                Text(post.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(Modifier.height(4.dp))
            }
            if (post.body.isNotBlank()) {
                Text(post.body, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Spacer(Modifier.height(6.dp))
            }
            when (post.kind) {
                SocialPostKind.PR -> PrPayload(post.payload)
                SocialPostKind.ROUTINE -> RoutinePayload(post.payload)
                SocialPostKind.STATS -> StatsPayload(post.payload)
                SocialPostKind.PHOTO -> {
                    val url = post.imageUrl
                    if (!url.isNullOrBlank()) {
                        AdaptivePhoto(
                            model = url,
                            contentDescription = stringResource(R.string.social_photo_open),
                            onClick = { onPhotoClick(url) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                SocialPostKind.STATUS -> Unit
            }
        }
    }
}

@Composable
private fun PrPayload(payload: JsonObject?) {
    val colors = LocalExtendedColors.current
    if (payload == null) return
    val weight = payload["weightKg"]?.jsonPrimitive?.doubleOrNull
    val reps = payload["reps"]?.jsonPrimitive?.intOrNull
    val rir = payload["rir"]?.jsonPrimitive?.intOrNull
    val e1rm = payload["e1rm"]?.jsonPrimitive?.doubleOrNull
    val text = buildList {
        if (weight != null && reps != null) add("$weight kg × $reps")
        if (rir != null) add("RIR $rir")
        if (e1rm != null) add("1RM est. ${"%.1f".format(java.util.Locale.ROOT, e1rm)} kg")
    }.joinToString(" · ")
    if (text.isNotBlank()) {
        EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
            Text(text, style = MaterialTheme.typography.titleSmall, color = colors.accent)
        }
    }
}

@Composable
private fun RoutinePayload(payload: JsonObject?) {
    val colors = LocalExtendedColors.current
    if (payload == null) return
    val planName = payload["planName"]?.jsonPrimitive?.contentOrNull
    val sessions = payload["sessions"] as? JsonArray
    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
        Column {
            if (!planName.isNullOrBlank()) {
                Text(planName, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            }
            sessions?.forEach { sessionElement ->
                val session = sessionElement as? JsonObject ?: return@forEach
                val sessionName = session["name"]?.jsonPrimitive?.contentOrNull ?: "-"
                val exercises = (session["exercises"] as? JsonArray)
                val names = exercises?.mapNotNull { ex ->
                    (ex as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
                }.orEmpty()
                Text(
                    text = "• $sessionName (${names.size}): ${names.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun StatsPayload(payload: JsonObject?) {
    val colors = LocalExtendedColors.current
    if (payload == null) return
    val workouts = payload["workouts"]?.jsonPrimitive?.intOrNull ?: 0
    val prs = payload["prs"]?.jsonPrimitive?.intOrNull ?: 0
    val volume = payload["volumeKg"]?.jsonPrimitive?.doubleOrNull ?: 0.0
    val monthlyVolume = payload["monthlyVolumeKg"]?.jsonPrimitive?.doubleOrNull ?: 0.0
    val streak = payload["streak"]?.jsonPrimitive?.intOrNull ?: 0
    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
        Text(
            text = stringResource(R.string.social_stat_workouts, workouts) + " · " +
                stringResource(R.string.social_stat_prs, prs) + " · " +
                stringResource(R.string.social_stat_volume, volume.toInt()) + " kg · " +
                stringResource(R.string.social_stat_monthly_volume, monthlyVolume.toInt()) + " · " +
                stringResource(R.string.social_stat_streak, streak),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun StatusPostDialog(onDismiss: () -> Unit, onPublish: (String?, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.social_compose_status)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text(stringResource(R.string.social_post_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it.take(2000) },
                    label = { Text(stringResource(R.string.social_post_body_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onPublish(title, body) }, enabled = body.isNotBlank()) {
                Text(stringResource(R.string.social_publish))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun PrPostDialog(
    prs: List<LocalPrOption>,
    onDismiss: () -> Unit,
    onPublish: (LocalPrOption, String) -> Unit,
) {
    var selected by remember { mutableStateOf(prs.firstOrNull()) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.social_compose_pr)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (prs.isEmpty()) {
                    Text(stringResource(R.string.social_post_pr_empty), style = MaterialTheme.typography.bodyMedium)
                } else {
                    prs.take(12).forEach { pr ->
                        SelectableSettingRow(
                            title = "${pr.exerciseName} · ${pr.weightKg} kg × ${pr.reps}",
                            subtitle = "${pr.type.name}${pr.rir?.let { " · RIR $it" }.orEmpty()}",
                            selected = selected == pr,
                            onClick = { selected = pr },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(500) },
                        label = { Text(stringResource(R.string.social_post_note_label)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { selected?.let { onPublish(it, note) } },
                enabled = selected != null,
            ) { Text(stringResource(R.string.social_publish)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun RoutinePostDialog(
    routines: List<ShareRoutineOption>,
    onDismiss: () -> Unit,
    onPublish: (ShareRoutineOption, String) -> Unit,
) {
    var selected by remember { mutableStateOf(routines.firstOrNull()) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.social_compose_routine)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (routines.isEmpty()) {
                    Text(stringResource(R.string.social_post_routine_empty), style = MaterialTheme.typography.bodyMedium)
                } else {
                    routines.forEach { routine ->
                        SelectableSettingRow(
                            title = routine.name,
                            subtitle = "${routine.sessionCount} · ${routine.scheduleType.name}",
                            selected = selected == routine,
                            onClick = { selected = routine },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(500) },
                        label = { Text(stringResource(R.string.social_post_note_label)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { selected?.let { onPublish(it, note) } },
                enabled = selected != null,
            ) { Text(stringResource(R.string.social_publish)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun NoteDialog(
    title: String,
    label: String,
    onDismiss: () -> Unit,
    onPublish: (String) -> Unit,
) {
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(500) },
                label = { Text(label) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onPublish(note) }) { Text(stringResource(R.string.social_publish)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun PhotoPostDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    onPublish: (String) -> Unit,
) {
    var caption by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.social_compose_photo)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                AdaptivePhoto(
                    model = uri,
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(1000) },
                    label = { Text(stringResource(R.string.social_post_caption_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.social_photo_format_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalExtendedColors.current.textSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onPublish(caption) }) { Text(stringResource(R.string.social_publish)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun AuthorProfileDialog(profile: SocialProfile, onDismiss: () -> Unit) {
    val colors = LocalExtendedColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(profile.displayName) },
        text = {
            Column {
                Text("@${profile.username}", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                if (!profile.bio.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(profile.bio, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                }
                Spacer(Modifier.height(10.dp))
                if (profile.stats != null) {
                    SectionLabel(stringResource(R.string.social_public_stats))
                    Spacer(Modifier.height(4.dp))
                    StatsSummary(profile.stats)
                } else {
                    Text(stringResource(R.string.social_no_public_stats), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
        },
    )
}

@Composable
private fun EditProfileDialog(
    initialUsername: String,
    initialDisplayName: String,
    initialBio: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String?) -> Unit,
) {
    var username by remember { mutableStateOf(initialUsername) }
    var displayName by remember { mutableStateOf(initialDisplayName) }
    var bio by remember { mutableStateOf(initialBio) }
    val valid = username.matches(Regex("^[A-Za-z0-9_]{3,24}$")) && displayName.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.social_edit_profile)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.social_username)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text(stringResource(R.string.social_display_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text(stringResource(R.string.social_bio)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(username, displayName, bio) },
                enabled = valid,
            ) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

private fun kindLabel(kind: SocialPostKind): Int = when (kind) {
    SocialPostKind.STATUS -> R.string.social_kind_status
    SocialPostKind.PR -> R.string.social_kind_pr
    SocialPostKind.ROUTINE -> R.string.social_kind_routine
    SocialPostKind.PHOTO -> R.string.social_kind_photo
    SocialPostKind.STATS -> R.string.social_kind_stats
}
