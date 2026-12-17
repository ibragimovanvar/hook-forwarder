package com.hookforwarder.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.hookforwarder.app.data.model.InstalledAppInfo
import com.hookforwarder.app.ui.MainUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppsScreen(
  state: MainUiState,
  onSearchQueryChange: (String) -> Unit,
  onShowSystemAppsToggle: (Boolean) -> Unit,
  onToggleApp: (String) -> Unit,
) {
  val filteredApps =
    remember(state.installedApps, state.appSearchQuery, state.showSystemApps, state.allowedApps) {
      val q = state.appSearchQuery.trim()
      state.installedApps.filter { app ->
        val visibleBySystem = state.showSystemApps || !app.isSystemApp || app.packageName in state.allowedApps
        val matchesQuery =
          q.isEmpty() ||
            app.appName.contains(q, ignoreCase = true) ||
            app.packageName.contains(q, ignoreCase = true)
        visibleBySystem && matchesQuery
      }
    }

  Column(modifier = Modifier.fillMaxSize()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = state.appSearchQuery,
        onValueChange = onSearchQueryChange,
        placeholder = { Text("Search apps or package names...") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
          if (state.appSearchQuery.isNotEmpty()) {
            IconButton(onClick = { onSearchQueryChange("") }) {
              Icon(Icons.Default.Clear, contentDescription = "Clear search")
            }
          }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${state.allowedApps.size} selected",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )

        FilterChip(
          selected = state.showSystemApps,
          onClick = { onShowSystemAppsToggle(!state.showSystemApps) },
          label = { Text("System apps") },
        )
      }
    }

    HorizontalDivider()

    if (state.appsLoading && state.installedApps.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    } else if (filteredApps.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
          text = "No matching apps found",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
      ) {
        items(filteredApps, key = { it.packageName }) { app ->
          AppRow(
            app = app,
            checked = app.packageName in state.allowedApps,
            onToggle = { onToggleApp(app.packageName) },
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
      }
    }
  }
}

@Composable
private fun AppRow(
  app: InstalledAppInfo,
  checked: Boolean,
  onToggle: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onToggle)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    AppIcon(packageName = app.packageName, modifier = Modifier.size(40.dp))
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = app.appName,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = app.packageName,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Checkbox(checked = checked, onCheckedChange = { onToggle() })
  }
}

@Composable
private fun AppIcon(packageName: String, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  var bitmap by remember(packageName) { mutableStateOf<ImageBitmap?>(null) }

  LaunchedEffect(packageName) {
    bitmap =
      withContext(Dispatchers.IO) {
        runCatching {
          val drawable = context.packageManager.getApplicationIcon(packageName)
          drawable.toBitmap(width = 96, height = 96).asImageBitmap()
        }.getOrNull()
      }
  }

  val loaded = bitmap
  if (loaded != null) {
    Image(
      bitmap = loaded,
      contentDescription = null,
      modifier = modifier,
    )
  } else {
    Icon(
      imageVector = Icons.Default.Android,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = modifier.padding(4.dp),
    )
  }
}
