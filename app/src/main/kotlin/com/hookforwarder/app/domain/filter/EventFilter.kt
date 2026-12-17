package com.hookforwarder.app.domain.filter

import com.hookforwarder.app.data.model.ExcludeRegexRule
import java.util.regex.PatternSyntaxException

object EventFilter {

  fun shouldExclude(title: String?, message: String, rules: List<ExcludeRegexRule>): Boolean {
    if (rules.isEmpty()) return false
    val safeTitle = title.orEmpty()
    for (rule in rules) {
      if (!rule.enabled || rule.pattern.isBlank()) continue
      val regex = compileIgnoreCaseOrNull(rule.pattern) ?: continue
      if (regex.containsMatchIn(safeTitle) || regex.containsMatchIn(message)) {
        return true
      }
    }
    return false
  }

  fun matchesSmsSender(originatingAddress: String?, allowlist: List<String>): Boolean {
    val sender = originatingAddress?.trim().orEmpty()
    if (sender.isEmpty() || allowlist.isEmpty()) return false
    return allowlist.any { entry ->
      val needle = entry.trim()
      needle.isNotEmpty() && sender.contains(needle, ignoreCase = true)
    }
  }

  fun isValidRegex(pattern: String): Boolean {
    if (pattern.isBlank()) return false
    return compileIgnoreCaseOrNull(pattern) != null
  }

  private fun compileIgnoreCaseOrNull(pattern: String): Regex? =
    try {
      Regex(pattern, setOf(RegexOption.IGNORE_CASE))
    } catch (_: PatternSyntaxException) {
      null
    }
}
