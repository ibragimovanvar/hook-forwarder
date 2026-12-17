package com.hookforwarder.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hookforwarder.app.data.model.ExcludeRegexRule
import com.hookforwarder.app.data.store.SettingsStore
import com.hookforwarder.app.domain.filter.EventFilter
import com.hookforwarder.app.ui.MainUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmsFiltersScreen(
  state: MainUiState,
  onAddSmsSender: (String) -> Unit,
  onRemoveSmsSender: (String) -> Unit,
  onToggleSmsPreset: (String) -> Unit,
  onAddAllUzPresets: () -> Unit,
  onAddExcludeRule: (String) -> Boolean,
  onUpdateExcludeRule: (String, String) -> Boolean,
  onToggleExcludeRule: (String) -> Unit,
  onRemoveExcludeRule: (String) -> Unit,
) {
  var senderInput by rememberSaveable { mutableStateOf("") }
  var regexInput by rememberSaveable { mutableStateOf("") }
  var regexInputError by rememberSaveable { mutableStateOf<String?>(null) }
  var editingRuleId by rememberSaveable { mutableStateOf<String?>(null) }
  var editingPattern by rememberSaveable { mutableStateOf("") }
  var editingError by rememberSaveable { mutableStateOf<String?>(null) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // Section 1: Allowed SMS Senders
    item {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Allowed SMS Senders",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = "Case-insensitive contains match on originating address.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            TextButton(onClick = onAddAllUzPresets) {
              Text("Add All UZ")
            }
          }

          Text(
            text = "Quick-add Uzbekistan Presets",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            SettingsStore.UZ_SMS_PRESETS.forEach { preset ->
              val selected = state.allowedSmsSenders.any { it.equals(preset, ignoreCase = true) }
              FilterChip(
                selected = selected,
                onClick = { onToggleSmsPreset(preset) },
                label = { Text(preset) },
                leadingIcon =
                  if (selected) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                  } else null,
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = senderInput,
              onValueChange = { senderInput = it },
              label = { Text("Add custom sender / prefix") },
              placeholder = { Text("e.g. Kapitalbank or +99890") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
              onClick = {
                if (senderInput.isNotBlank()) {
                  onAddSmsSender(senderInput)
                  senderInput = ""
                }
              },
              enabled = senderInput.isNotBlank(),
            ) {
              Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Add")
            }
          }

          if (state.allowedSmsSenders.isNotEmpty()) {
            HorizontalDivider()
            Text(
              text = "Active Allowlist (${state.allowedSmsSenders.size})",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              state.allowedSmsSenders.forEach { sender ->
                InputChip(
                  selected = true,
                  onClick = { onRemoveSmsSender(sender) },
                  label = { Text(sender) },
                  trailingIcon = {
                    Icon(
                      Icons.Default.Close,
                      contentDescription = "Remove $sender",
                      modifier = Modifier.size(16.dp),
                    )
                  },
                )
              }
            }
          } else {
            Text(
              text = "No SMS senders allowlisted yet. Tap a preset above or add one.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    // Section 2: Exclude Regex Patterns
    item {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Exclude Regex Filters",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Case-insensitive regex matched against title & body. Matched events (e.g. OTPs, passwords) are silently dropped.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = regexInput,
              onValueChange = {
                regexInput = it
                regexInputError =
                  if (it.isBlank() || EventFilter.isValidRegex(it.trim())) null
                  else "Invalid regex syntax"
              },
              label = { Text("New exclude regex") },
              placeholder = { Text("\\b(otp|parol|kod)\\b") },
              isError = regexInputError != null,
              supportingText = regexInputError?.let { err -> { Text(err) } },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
              onClick = {
                if (onAddExcludeRule(regexInput)) {
                  regexInput = ""
                  regexInputError = null
                } else {
                  regexInputError = "Invalid regex syntax"
                }
              },
              enabled = regexInput.isNotBlank() && regexInputError == null,
              modifier = Modifier.padding(top = 8.dp),
            ) {
              Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Add")
            }
          }
        }
      }
    }

    items(state.excludeRules, key = { it.id }) { rule ->
      ExcludeRuleCard(
        rule = rule,
        onToggle = { onToggleExcludeRule(rule.id) },
        onEdit = {
          editingRuleId = rule.id
          editingPattern = rule.pattern
          editingError = null
        },
        onDelete = { onRemoveExcludeRule(rule.id) },
      )
    }
  }

  val targetEditId = editingRuleId
  if (targetEditId != null) {
    AlertDialog(
      onDismissRequest = { editingRuleId = null },
      title = { Text("Edit Exclude Regex") },
      text = {
        OutlinedTextField(
          value = editingPattern,
          onValueChange = {
            editingPattern = it
            editingError =
              if (EventFilter.isValidRegex(it.trim())) null else "Invalid regex syntax"
          },
          label = { Text("Regex pattern") },
          isError = editingError != null,
          supportingText = editingError?.let { err -> { Text(err) } },
          singleLine = false,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (onUpdateExcludeRule(targetEditId, editingPattern)) {
              editingRuleId = null
            } else {
              editingError = "Invalid regex syntax"
            }
          },
          enabled = editingPattern.isNotBlank() && editingError == null,
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { editingRuleId = null }) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun ExcludeRuleCard(
  rule: ExcludeRegexRule,
  onToggle: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  Card(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Text(
          text = rule.pattern,
          style = MaterialTheme.typography.bodyMedium,
          fontFamily = FontFamily.Monospace,
          color =
            if (rule.enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = if (rule.enabled) "Active (case-insensitive)" else "Disabled",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      IconButton(onClick = onEdit) {
        Icon(Icons.Default.Edit, contentDescription = "Edit regex")
      }
      IconButton(onClick = onDelete) {
        Icon(Icons.Default.Delete, contentDescription = "Delete regex")
      }
      Switch(checked = rule.enabled, onCheckedChange = { onToggle() })
    }
  }
}
