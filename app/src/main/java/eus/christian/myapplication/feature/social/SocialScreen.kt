package eus.christian.myapplication.feature.social

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.ClickableText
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
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import eus.christian.myapplication.data.remote.SocialReply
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
    var showMyProfile by remember { mutableStateOf(false) }
    var showEditProfile by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPrDialog by remember { mutableStateOf(false) }
    var showRoutineDialog by remember { mutableStateOf(false) }
    var showStatsDialog by remember { mutableStateOf(false) }
    var pendingPr by remember { mutableStateOf<LocalPrOption?>(null) }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedAuthor by remember { mutableStateOf<SocialProfile?>(null) }
    var deletePostTarget by remember { mutableStateOf<SocialPost?>(null) }
    var expandedPhotoUrl by remember { mutableStateOf<String?>(null) }
    var blogText by rememberSaveable { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<ReplyTarget?>(null) }
    var replyText by rememberSaveable { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.uploadAvatar(uri)
    }
    val postPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingPhotoUri = uri
    }
    val mentionProfiles = remember(state.profiles, state.profile, state.feed) {
        (state.profiles + listOfNotNull(state.profile) +
            state.feed.mapNotNull { it.author } +
            state.feed.flatMap { it.replies }.mapNotNull { it.author })
            .distinctBy { it.username.lowercase() }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileAvatarButton(
                        profile = profile,
                        size = 64.dp,
                        onClick = { showMyProfile = true },
                        contentDescription = stringResource(R.string.social_view_profile),
                    )
                    Spacer(Modifier.size(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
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
                    }
                    TextButton(onClick = { showMyProfile = true }) {
                        Text(stringResource(R.string.social_view_profile))
                    }
                }

                Spacer(Modifier.height(14.dp))
                EmberCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SectionLabel(stringResource(R.string.social_compose_title))
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = blogText,
                            onValueChange = { blogText = it.take(2000) },
                            placeholder = { Text(stringResource(R.string.social_blog_placeholder)) },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                            maxLines = 5,
                        )
                        MentionSuggestions(
                            text = blogText,
                            profiles = mentionProfiles.filter { it.id != profile?.id },
                            onPick = { username -> blogText = applyMention(blogText, username) },
                        )
                        pendingPr?.let { pr ->
                            Spacer(Modifier.height(6.dp))
                            EmberCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "PR · ${pr.exerciseName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${pr.weightKg} kg × ${pr.reps}" +
                                                (pr.rir?.let { " · RIR $it" } ?: ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                        )
                                    }
                                    TextButton(onClick = { pendingPr = null }) {
                                        Text(stringResource(R.string.social_remove_attachment))
                                    }
                                }
                            }
                        }
                        if (pendingPhotoUri != null) {
                            Spacer(Modifier.height(6.dp))
                            Column(modifier = Modifier.fillMaxWidth()) {
                                AdaptivePhoto(
                                    model = pendingPhotoUri,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(onClick = { pendingPhotoUri = null }) {
                                        Text(stringResource(R.string.social_remove_attachment))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TextButton(onClick = { showPrDialog = true }) { Text(stringResource(R.string.social_compose_pr)) }
                            TextButton(onClick = { showRoutineDialog = true }) { Text(stringResource(R.string.social_compose_routine)) }
                            TextButton(onClick = {
                                postPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) { Text(stringResource(R.string.social_compose_photo)) }
                            TextButton(onClick = { showStatsDialog = true }) { Text(stringResource(R.string.social_compose_stats)) }
                        }
                        Spacer(Modifier.height(4.dp))
                        PillButton(
                            text = stringResource(R.string.social_publish),
                            onClick = {
                                val text = blogText.trim()
                                val pr = pendingPr
                                val photo = pendingPhotoUri
                                if (pr != null) {
                                    viewModel.publishPr(pr, text, photo)
                                } else if (photo != null) {
                                    viewModel.publishPhoto(photo, text)
                                } else if (text.isNotEmpty()) {
                                    viewModel.publishStatus(null, text)
                                }
                                blogText = ""
                                pendingPr = null
                                pendingPhotoUri = null
                            },
                            enabled = (blogText.isNotBlank() || pendingPr != null || pendingPhotoUri != null) && !state.busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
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
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                PostCard(
                                    post = post,
                                    mentionProfiles = mentionProfiles,
                                    ownProfileId = profile?.id,
                                    onAuthorClick = { author -> if (author != null) selectedAuthor = author },
                                    onMentionClick = { username ->
                                        mentionProfiles.firstOrNull { it.username.equals(username, ignoreCase = true) }
                                            ?.let { selectedAuthor = it }
                                    },
                                    onPhotoClick = { url -> expandedPhotoUrl = url },
                                    onReply = { replyTo ->
                                        replyingTo = ReplyTarget(
                                            postId = post.id,
                                            parentReplyId = replyTo?.id,
                                            mentionUsername = replyTo?.author?.username,
                                        )
                                        replyText = replyTo?.author?.username?.let { "@$it " }.orEmpty()
                                    },
                                    onDeleteReply = { reply -> viewModel.deleteReply(post.id, reply) },
                                    onDelete = { deletePostTarget = post },
                                )
                                if (replyingTo?.postId == post.id) {
                                    val target = replyingTo
                                    ReplyComposer(
                                        value = replyText,
                                        onChange = { replyText = it },
                                        mentionProfiles = mentionProfiles.filter { it.id != profile?.id },
                                        replyingToUsername = target?.mentionUsername,
                                        sending = state.busy,
                                        onCancel = {
                                            replyingTo = null
                                            replyText = ""
                                        },
                                        onSend = {
                                            val body = replyText.trim()
                                            if (body.isNotEmpty()) {
                                                viewModel.createReply(post.id, body, target?.parentReplyId)
                                                replyingTo = null
                                                replyText = ""
                                            }
                                        },
                                    )
                                }
                            }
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
    if (showMyProfile) {
        MyProfileDialog(
            profile = state.profile,
            autoPublicStats = state.autoPublicStats,
            onToggleAutoStats = viewModel::setAutoPublicStats,
            onChangePhoto = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onEditProfile = {
                showMyProfile = false
                showEditProfile = true
            },
            onSignOut = {
                showMyProfile = false
                viewModel.signOut()
            },
            onDeleteAccount = {
                showMyProfile = false
                showDeleteConfirm = true
            },
            onDismiss = { showMyProfile = false },
        )
    }
    if (showPrDialog) {
        PrAttachDialog(
            prs = state.localPrs,
            onDismiss = { showPrDialog = false },
            onAttach = { pr ->
                pendingPr = pr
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
    selectedAuthor?.let { author ->
        AuthorProfileDialog(profile = author, onDismiss = { selectedAuthor = null })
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
    val placeholder = remember(colors) { ColorPainter(colors.bgRaised) }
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
            placeholder = placeholder,
            error = placeholder,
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

private data class ReplyTarget(
    val postId: String,
    val parentReplyId: String?,
    val mentionUsername: String?,
)

@Composable
private fun ProfileAvatarButton(
    profile: SocialProfile?,
    size: Dp,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentDescription: String? = null,
) {
    val colors = LocalExtendedColors.current
    val clickModifier = if (onClick != null) Modifier.feedbackClick(onClick = onClick) else Modifier
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.mutedFill)
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (!profile?.avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = profile?.avatarUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        } else {
            Text(
                text = (profile?.displayName ?: profile?.username ?: "?").take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun MentionText(
    text: String,
    mentionProfiles: List<SocialProfile>,
    onMentionClick: (String) -> Unit,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    val colors = LocalExtendedColors.current
    val annotated = remember(text, colors.accent) {
        val regex = Regex("(?<![A-Za-z0-9_])@([A-Za-z0-9_]{3,24})")
        buildAnnotatedString {
            append(text)
            regex.findAll(text).forEach { match ->
                addStyle(
                    SpanStyle(color = colors.accent, fontWeight = FontWeight.SemiBold),
                    match.range.first,
                    match.range.last + 1,
                )
                addStringAnnotation(
                    tag = "mention",
                    annotation = match.groupValues[1],
                    start = match.range.first,
                    end = match.range.last + 1,
                )
            }
        }
    }
    ClickableText(
        text = annotated,
        style = style.copy(color = color),
        maxLines = maxLines,
        modifier = modifier,
        onClick = { offset ->
            val username = annotated.getStringAnnotations("mention", offset, offset).firstOrNull()?.item
            if (username != null && mentionProfiles.any { it.username.equals(username, ignoreCase = true) }) {
                onMentionClick(username)
            }
        },
    )
}

private fun activeMentionQuery(text: String): String? {
    val at = text.lastIndexOf('@')
    if (at < 0) return null
    if (at > 0 && (text[at - 1].isLetterOrDigit() || text[at - 1] == '_')) return null
    val query = text.substring(at + 1)
    if (query.any { !(it.isLetterOrDigit() || it == '_') }) return null
    if (query.length > 24) return null
    return query
}

private fun applyMention(text: String, username: String): String {
    val at = text.lastIndexOf('@')
    return if (at < 0) "$text@$username " else text.substring(0, at) + "@$username "
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MentionSuggestions(
    text: String,
    profiles: List<SocialProfile>,
    onPick: (String) -> Unit,
) {
    val query = activeMentionQuery(text) ?: return
    val candidates = profiles
        .filter { it.username.startsWith(query, ignoreCase = true) }
        .take(6)
    if (candidates.isEmpty()) return
    val colors = LocalExtendedColors.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    ) {
        candidates.forEach { profile ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(colors.accentSoft)
                    .feedbackClick { onPick(profile.username) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "@${profile.username}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accent,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReplyComposer(
    value: String,
    onChange: (String) -> Unit,
    mentionProfiles: List<SocialProfile>,
    replyingToUsername: String?,
    sending: Boolean,
    onCancel: () -> Unit,
    onSend: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
        Column {
            if (!replyingToUsername.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.social_reply_to, replyingToUsername),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accent,
                )
                Spacer(Modifier.height(4.dp))
            }
            OutlinedTextField(
                value = value,
                onValueChange = { onChange(it.take(1000)) },
                placeholder = { Text(stringResource(R.string.social_reply_placeholder)) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 4,
            )
            MentionSuggestions(
                text = value,
                profiles = mentionProfiles,
                onPick = { username -> onChange(applyMention(value, username)) },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) }
                TextButton(onClick = onSend, enabled = value.isNotBlank() && !sending) {
                    Text(stringResource(R.string.social_reply))
                }
            }
        }
    }
}

private fun formatPostTime(raw: String?): String =
    raw?.replace('T', ' ')?.take(16).orEmpty()

@Composable
private fun PostCard(
    post: SocialPost,
    mentionProfiles: List<SocialProfile>,
    ownProfileId: String?,
    onAuthorClick: (SocialProfile?) -> Unit,
    onMentionClick: (String) -> Unit,
    onPhotoClick: (String) -> Unit,
    onReply: (SocialReply?) -> Unit,
    onDeleteReply: (SocialReply) -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileAvatarButton(
                    profile = post.author,
                    size = 40.dp,
                    onClick = if (post.author != null) ({ onAuthorClick(post.author) }) else null,
                    contentDescription = stringResource(R.string.social_view_profile),
                )
                Spacer(Modifier.size(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .feedbackClick(enabled = post.author != null) { onAuthorClick(post.author) },
                ) {
                    Text(
                        text = post.author?.displayName ?: post.author?.username ?: "—",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "@${post.author?.username.orEmpty()} · ${formatPostTime(post.createdAt)}",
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
                MentionText(
                    text = post.title,
                    mentionProfiles = mentionProfiles,
                    onMentionClick = onMentionClick,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
            }
            if (post.body.isNotBlank()) {
                MentionText(
                    text = post.body,
                    mentionProfiles = mentionProfiles,
                    onMentionClick = onMentionClick,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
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
            if (post.kind != SocialPostKind.PHOTO && !post.imageUrl.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                AdaptivePhoto(
                    model = post.imageUrl,
                    contentDescription = stringResource(R.string.social_photo_open),
                    onClick = { onPhotoClick(post.imageUrl) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (post.replies.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                SectionLabel(stringResource(R.string.social_replies_title))
                Spacer(Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    post.replies.forEach { reply ->
                        val nested = reply.parentReplyId != null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = if (nested) 18.dp else 0.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            ProfileAvatarButton(
                                profile = reply.author,
                                size = 28.dp,
                                onClick = if (reply.author != null) ({ onAuthorClick(reply.author) }) else null,
                                contentDescription = stringResource(R.string.social_view_profile),
                            )
                            Spacer(Modifier.size(8.dp))
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.bgRaised2)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = reply.author?.displayName ?: "—",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textPrimary,
                                    )
                                    Spacer(Modifier.size(4.dp))
                                    Text(
                                        text = "@${reply.author?.username.orEmpty()} · ${formatPostTime(reply.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                MentionText(
                                    text = reply.body,
                                    mentionProfiles = mentionProfiles,
                                    onMentionClick = onMentionClick,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { onReply(reply) }) {
                                        Text(stringResource(R.string.social_reply))
                                    }
                                    if (reply.authorId == ownProfileId) {
                                        TextButton(onClick = { onDeleteReply(reply) }) {
                                            Text(stringResource(R.string.social_remove_reply), color = colors.danger)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { onReply(null) }) {
                    Text(stringResource(R.string.social_reply))
                }
                if (post.authorId == ownProfileId) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.social_delete_post), color = colors.danger)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MyProfileDialog(
    profile: SocialProfile?,
    autoPublicStats: Boolean,
    onToggleAutoStats: (Boolean) -> Unit,
    onChangePhoto: () -> Unit,
    onEditProfile: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.social_profile)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ProfileAvatarButton(
                    profile = profile,
                    size = 88.dp,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    onClick = onChangePhoto,
                    contentDescription = stringResource(R.string.social_change_photo),
                )
                Spacer(Modifier.height(8.dp))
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
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = profile?.bio.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                profile?.stats?.let { stats ->
                    Spacer(Modifier.height(10.dp))
                    StatsSummary(stats)
                }
                Spacer(Modifier.height(8.dp))
                ToggleSettingRow(
                    title = stringResource(R.string.social_auto_stats),
                    subtitle = stringResource(R.string.social_auto_stats_subtitle),
                    checked = autoPublicStats,
                    onCheckedChange = onToggleAutoStats,
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = onChangePhoto) {
                        Text(stringResource(R.string.social_change_photo))
                    }
                    TextButton(onClick = onEditProfile) {
                        Text(stringResource(R.string.social_edit_profile))
                    }
                    TextButton(onClick = onSignOut) {
                        Text(stringResource(R.string.social_logout))
                    }
                }
                TextButton(onClick = onDeleteAccount) {
                    Text(stringResource(R.string.social_delete_account), color = colors.danger)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close))
            }
        },
    )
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
private fun PrAttachDialog(
    prs: List<LocalPrOption>,
    onDismiss: () -> Unit,
    onAttach: (LocalPrOption) -> Unit,
) {
    var selected by remember { mutableStateOf(prs.firstOrNull()) }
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
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { selected?.let(onAttach) },
                enabled = selected != null,
            ) { Text(stringResource(R.string.social_attach)) }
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
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ProfileAvatarButton(
                    profile = profile,
                    size = 72.dp,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(8.dp))
                Text(profile.displayName, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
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
