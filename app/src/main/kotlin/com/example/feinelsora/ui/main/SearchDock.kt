package com.example.feinelsora.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.feinelsora.R
import com.example.feinelsora.data.SearchFilter

@Composable
fun SearchDock(
  query: String,
  onQueryChange: (String) -> Unit,
  isRecording: Boolean,
  isBusy: Boolean,
  hint: String,
  micEnabled: Boolean,
  isSearching: Boolean,
  onMicClick: () -> Unit,
  onClearClick: () -> Unit,
  onSubmit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    shadowElevation = 10.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      DockHint(isRecording = isRecording, isBusy = isBusy, hint = hint)
      FallbackSearchBar(
        query = query,
        onQueryChange = onQueryChange,
        isSearching = isSearching,
        onClearClick = onClearClick,
        onSubmit = onSubmit,
      )
      MicrophoneButton(isRecording = isRecording, enabled = micEnabled, onClick = onMicClick)
    }
  }
}

@Composable
private fun DockHint(
  isRecording: Boolean,
  isBusy: Boolean,
  hint: String,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.height(18.dp), contentAlignment = Alignment.Center) {
    when {
      isRecording -> {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(Modifier.size(7.dp).background(MaterialTheme.colorScheme.error, CircleShape))
          Text(
            text = hint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
      isBusy -> {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          CircularProgressIndicator(
            modifier = Modifier.size(11.dp),
            strokeWidth = 1.5.dp,
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.outlineVariant,
          )
          Text(
            text = hint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      else -> {
        Text(
          text = hint,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
fun FallbackSearchBar(
  query: String,
  onQueryChange: (String) -> Unit,
  isSearching: Boolean,
  onClearClick: () -> Unit,
  onSubmit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedTextField(
    value = query,
    onValueChange = onQueryChange,
    modifier = modifier.fillMaxWidth(),
    placeholder = {
      Text(
        text = stringResource(R.string.fallback_placeholder),
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    trailingIcon = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (query.isNotEmpty()) {
          IconButton(onClick = onClearClick, modifier = Modifier.size(40.dp)) {
            Icon(
              painter = painterResource(R.drawable.ic_close),
              contentDescription = stringResource(R.string.clear_search),
              modifier = Modifier.size(17.dp),
            )
          }
        }
        FilledIconButton(
          onClick = onSubmit,
          enabled = query.isNotBlank() && !isSearching,
          modifier = Modifier.size(40.dp),
          shape = CircleShape,
          colors =
            IconButtonDefaults.filledIconButtonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
              disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
              disabledContentColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.40f),
            ),
        ) {
          if (isSearching) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
            )
          } else {
            Icon(
              painter = painterResource(R.drawable.ic_search),
              contentDescription = stringResource(R.string.search),
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    },
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyLarge,
    shape = RoundedCornerShape(18.dp),
    keyboardOptions =
      KeyboardOptions(
        capitalization = KeyboardCapitalization.Sentences,
        imeAction = ImeAction.Search,
      ),
    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        focusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
      ),
  )
}

@Composable
fun MicrophoneButton(
  isRecording: Boolean,
  enabled: Boolean = true,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.size(84.dp), contentAlignment = Alignment.Center) {
    if (isRecording) {
      Box(
        modifier =
          Modifier.size(84.dp)
            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f), CircleShape)
      )
    }
    Surface(
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.size(72.dp),
      shape = CircleShape,
      color =
        when {
          isRecording -> MaterialTheme.colorScheme.error
          !enabled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
          else -> MaterialTheme.colorScheme.primary
        },
      contentColor =
        if (isRecording) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
      shadowElevation = if (enabled) 6.dp else 0.dp,
    ) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(
          painter = painterResource(if (isRecording) R.drawable.ic_stop else R.drawable.ic_mic),
          contentDescription =
            stringResource(
              if (isRecording) R.string.stop_voice_search else R.string.start_voice_search
            ),
          modifier = Modifier.size(30.dp),
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterChips(
  filters: List<SearchFilter>,
  onRemove: (SearchFilter) -> Unit,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    filters.forEach { filter ->
      RemovableFilterChip(label = filter.label, onRemove = { onRemove(filter) })
    }
  }
}

@Composable
private fun RemovableFilterChip(
  label: String,
  onRemove: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onRemove,
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = MaterialTheme.colorScheme.primaryContainer,
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
  ) {
    Row(
      modifier = Modifier.padding(start = 12.dp, end = 9.dp, top = 7.dp, bottom = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Text(text = label, style = MaterialTheme.typography.labelMedium)
      Icon(
        painter = painterResource(R.drawable.ic_close),
        contentDescription = stringResource(R.string.remove_filter, label),
        modifier = Modifier.size(13.dp),
      )
    }
  }
}
