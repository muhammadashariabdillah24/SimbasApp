package com.example.simbasapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.simbasapp.utils.toInitials

@Composable
fun LoadingIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

@Composable
fun StatusBadge(status: String, modifier: Modifier = Modifier) {
    val (bgColor, textColor, label) = when (status.uppercase()) {
        "APPROVED", "ON_TIME" -> Triple(
            Color(0xFFE8F5E9),
            Color(0xFF2E7D32),
            if (status.equals("ON_TIME", true)) "Tepat Waktu" else "Disetujui"
        )
        "REJECTED", "ABSENT" -> Triple(
            Color(0xFFFFEBEE),
            Color(0xFFC62828),
            if (status.equals("ABSENT", true)) "Tidak Hadir" else "Ditolak"
        )
        "LATE" -> Triple(
            Color(0xFFFFF3E0),
            Color(0xFFEF6C00),
            "Terlambat"
        )
        "ON_LEAVE" -> Triple(
            Color(0xFFEDE7F6),
            Color(0xFF5E35B1),
            "Sedang Cuti/Izin"
        )
        "NOT_CLOCKED_IN" -> Triple(
            Color(0xFFF5F5F5),
            Color(0xFF616161),
            "Belum Absen"
        )
        "CANCELLED" -> Triple(
            Color(0xFFEEEEEE),
            Color(0xFF616161),
            "Dibatalkan"
        )
        else -> Triple(
            Color(0xFFE3F2FD),
            Color(0xFF1565C0),
            "Menunggu"
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bgColor
    ) {
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ErrorView(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = onRetry) {
            Text("Coba Lagi")
        }
    }
}

@Composable
fun ProfileAvatar(
    name: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp
) {
    val avatarModifier = modifier
        .size(size)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.primary)
        .border(2.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f), CircleShape)

    if (!avatarUrl.isNullOrBlank()) {
        AsyncImage(
            model = avatarUrl,
            contentDescription = "Foto Profil $name",
            contentScale = ContentScale.Crop,
            modifier = avatarModifier
        )
    } else {
        Box(
            modifier = avatarModifier,
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = name.toInitials(),
                style = if (size >= 56.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}