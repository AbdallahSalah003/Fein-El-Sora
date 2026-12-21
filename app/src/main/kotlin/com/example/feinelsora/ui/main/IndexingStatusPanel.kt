package com.example.feinelsora.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.feinelsora.R
import com.example.feinelsora.index.IndexingError
import com.example.feinelsora.index.IndexingPhase
import com.example.feinelsora.index.IndexingState
import com.example.feinelsora.index.PauseReason
import com.example.feinelsora.index.PhotoAccess

@Composable
fun IndexingStatusPanel(
  state: IndexingState,
  photoAccess: PhotoAccess,
  onRequestPermission: () -> Unit,
  onStartIndexing: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = stringResource(R.string.indexing_title),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
      )
      when (photoAccess) {
        PhotoAccess.NONE -> {
          Text(
            text = stringResource(R.string.indexing_permission_missing),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Button(onClick = onRequestPermission) {
            Text(text = stringResource(R.string.indexing_allow_photos))
          }
        }
        PhotoAccess.PARTIAL,
        PhotoAccess.FULL -> {
          if (photoAccess == PhotoAccess.PARTIAL) {
            Text(
              text = stringResource(R.string.indexing_partial_access),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IndexingStateContent(
            state = state,
            photoAccess = photoAccess,
            onRequestPermission = onRequestPermission,
            onStartIndexing = onStartIndexing,
          )
        }
      }
    }
  }
}

@Composable
private fun IndexingStateContent(
  state: IndexingState,
  photoAccess: PhotoAccess,
  onRequestPermission: () -> Unit,
  onStartIndexing: () -> Unit,
) {
  when (state.phase) {
    IndexingPhase.IDLE -> {
      if (state.indexedCount > 0) {
        IndexingSummaryText(state.indexedCount)
      } else {
        Text(
          text = stringResource(R.string.indexing_idle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      IndexingActions(
        photoAccess = photoAccess,
        primaryLabel =
          stringResource(
            if (state.indexedCount > 0) R.string.indexing_check_new else R.string.indexing_start
          ),
        onPrimary = onStartIndexing,
        onRequestPermission = onRequestPermission,
      )
    }
    IndexingPhase.SCANNING -> {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        CircularProgressIndicator(
          modifier = Modifier.size(16.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.outlineVariant,
        )
        Text(
          text = stringResource(R.string.indexing_scanning),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    IndexingPhase.INDEXING -> {
      Text(
        text =
          stringResource(
            R.string.indexing_progress,
            state.processedCount.coerceAtMost(state.totalCount),
            state.totalCount,
          ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      val progress =
        if (state.totalCount > 0) {
          (state.processedCount.toFloat() / state.totalCount).coerceIn(0f, 1f)
        } else {
          0f
        }
      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(4.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
      )
      if (state.failedCount > 0) {
        IndexingSkippedText(state.failedCount)
      }
    }
    IndexingPhase.COMPLETED -> {
      IndexingSummaryText(state.indexedCount)
      if (state.failedCount > 0) {
        IndexingSkippedText(state.failedCount)
      }
      IndexingActions(
        photoAccess = photoAccess,
        primaryLabel = stringResource(R.string.indexing_check_new),
        onPrimary = onStartIndexing,
        onRequestPermission = onRequestPermission,
      )
    }
    IndexingPhase.PAUSED -> {
      Text(
        text = stringResource(R.string.indexing_paused),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text =
          stringResource(
            when (state.pauseReason) {
              PauseReason.THERMAL -> R.string.indexing_paused_thermal
              PauseReason.LOW_BATTERY -> R.string.indexing_paused_battery
              null -> R.string.indexing_paused
            }
          ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      IndexingActions(
        photoAccess = photoAccess,
        primaryLabel = stringResource(R.string.indexing_resume),
        onPrimary = onStartIndexing,
        onRequestPermission = onRequestPermission,
      )
    }
    IndexingPhase.ERROR -> {
      Text(
        text = stringResource(indexingErrorMessageRes(state.error)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
      )
      IndexingActions(
        photoAccess = photoAccess,
        primaryLabel = stringResource(R.string.indexing_retry),
        onPrimary = onStartIndexing,
        onRequestPermission = onRequestPermission,
      )
    }
  }
}

@Composable
private fun IndexingSummaryText(indexedCount: Int) {
  Text(
    text = pluralStringResource(R.plurals.indexing_completed_count, indexedCount, indexedCount),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurface,
  )
}

@Composable
private fun IndexingSkippedText(failedCount: Int) {
  Text(
    text = pluralStringResource(R.plurals.indexing_skipped_count, failedCount, failedCount),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
private fun IndexingActions(
  photoAccess: PhotoAccess,
  primaryLabel: String,
  onPrimary: () -> Unit,
  onRequestPermission: () -> Unit,
) {
  if (photoAccess == PhotoAccess.PARTIAL) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(onClick = onRequestPermission, modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.indexing_allow_more_photos))
      }
      Button(onClick = onPrimary, modifier = Modifier.fillMaxWidth()) {
        Text(text = primaryLabel)
      }
    }
  } else {
    Button(onClick = onPrimary) {
      Text(text = primaryLabel)
    }
  }
}

private fun indexingErrorMessageRes(error: IndexingError?): Int =
  when (error) {
    IndexingError.MODEL_MISSING -> R.string.indexing_error_model_missing
    IndexingError.MODEL_LOAD_FAILED -> R.string.indexing_error_model_load_failed
    IndexingError.SCAN_FAILED -> R.string.indexing_error_scan_failed
    IndexingError.DATABASE_FAILED -> R.string.indexing_error_database_failed
    IndexingError.INDEXING_FAILED,
    null -> R.string.indexing_error_indexing_failed
  }
