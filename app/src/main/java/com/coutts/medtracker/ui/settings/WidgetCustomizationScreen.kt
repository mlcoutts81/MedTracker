@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.coutts.medtracker.ui.settings

import android.appwidget.AppWidgetManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.coutts.medtracker.data.model.MedicationIconType
import com.coutts.medtracker.domain.model.AppFlavorConfig
import com.coutts.medtracker.ui.components.MedicationTypeIcons
import com.coutts.medtracker.ui.components.expressiveConnectedToggleShapes
import com.coutts.medtracker.ui.theme.GoogleSansFlexFamily
import com.coutts.medtracker.ui.util.LocalSystemDateTimeFormatter
import com.coutts.medtracker.widget.WidgetBackgroundStyle
import com.coutts.medtracker.widget.WidgetColorResolver
import com.coutts.medtracker.widget.WidgetShapePreset
import com.coutts.medtracker.widget.WidgetStyleConfig
import com.coutts.medtracker.widget.computeSafeBoxDp

@Composable
fun WidgetCustomizationDialog(
  initialConfig: WidgetStyleConfig,
  onSave: (WidgetStyleConfig) -> Unit,
  onDismiss: () -> Unit,
  appThemeMode: AppThemeMode = AppThemeMode.SYSTEM,
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties =
      DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = true,
      ),
  ) {
    Surface(modifier = Modifier.fillMaxSize()) {
      WidgetCustomizationScreen(
        initialConfig = initialConfig,
        onSave = onSave,
        onCancel = onDismiss,
        appThemeMode = appThemeMode,
      )
    }
  }
}

@Composable
fun WidgetCustomizationScreen(
  initialConfig: WidgetStyleConfig,
  onSave: (WidgetStyleConfig) -> Unit,
  onCancel: () -> Unit,
  appThemeMode: AppThemeMode = AppThemeMode.SYSTEM,
  @Suppress("UNUSED_PARAMETER") targetAppWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
  modifier: Modifier = Modifier,
) {
  var selectedPresetName by rememberSaveable { mutableStateOf(initialConfig.shapePreset.name) }
  var selectedBgName by rememberSaveable { mutableStateOf(initialConfig.backgroundStyle.name) }

  val selectedPreset = WidgetShapePreset.fromPersistedValue(selectedPresetName)
  val selectedBg = WidgetBackgroundStyle.fromPersistedValue(selectedBgName)

  val draftConfig =
    WidgetStyleConfig(
      shapePreset = selectedPreset,
      backgroundStyle = selectedBg,
    )

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = "Customize Home Screen Widget",
            style = MaterialTheme.typography.titleLargeEmphasized,
            modifier = Modifier.semantics { heading() },
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onCancel,
            modifier =
              Modifier
                .size(48.dp)
                .semantics { contentDescription = "Close widget customization" },
          ) {
            Icon(imageVector = Icons.Rounded.Close, contentDescription = null)
          }
        },
      )
    },
    bottomBar = {
      Surface(
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
          Button(
            onClick = { onSave(draftConfig) },
            shape = CircleShape,
            modifier =
              Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .semantics { contentDescription = "Save Widget Style and update home screen widget" },
          ) {
            Icon(
              imageVector = Icons.Rounded.Check,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Save Widget Style",
              style = MaterialTheme.typography.labelLargeEmphasized,
            )
          }
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier =
          Modifier
            .widthIn(max = 680.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        // 1. Live Interactive Centered 2x2 "Up Next" Preview Card
        item(key = "live_preview") {
          LiveWidgetShapePreview(
            config = draftConfig,
            appThemeMode = appThemeMode,
          )
        }

        // 2. Widget Background Style Card
        item(key = "bg_controls") {
          ElevatedCard(
            shape = RoundedCornerShape(24.dp),
            colors =
              CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
              ),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Widget Background",
                style = MaterialTheme.typography.titleMediumEmphasized,
              )
              val bgOptions = WidgetBackgroundStyle.entries
              Row(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement =
                  Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
              ) {
                bgOptions.forEachIndexed { idx, bgStyle ->
                  val isSelected = selectedBg == bgStyle
                  ToggleButton(
                    checked = isSelected,
                    onCheckedChange = { selectedBgName = bgStyle.name },
                    shapes = expressiveConnectedToggleShapes(index = idx, count = bgOptions.size),
                    modifier =
                      Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics {
                          role = Role.RadioButton
                          contentDescription = "Widget background: ${bgStyle.label}"
                        },
                  ) {
                    Text(
                      text = bgStyle.label,
                      style =
                        if (isSelected) {
                          MaterialTheme.typography.labelLargeEmphasized
                        } else {
                          MaterialTheme.typography.labelLarge
                        },
                      maxLines = 1,
                    )
                  }
                }
              }
            }
          }
        }

        // 3. Curated 12-Shape MaterialShapes Grid
        item(key = "shape_grid_heading") {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "Material 3 Expressive Shapes",
              style = MaterialTheme.typography.titleLargeEmphasized,
              modifier = Modifier.semantics { heading() },
            )
            Text(
              text = "1:1 aspect-locked silhouettes tinted natively with Pixel Material You tokens.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        item(key = "shape_grid") {
          Column(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            WidgetShapePreset.entries.chunked(3).forEach { rowPresets ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                rowPresets.forEach { preset ->
                  ShapePresetGridCard(
                    preset = preset,
                    selected = selectedPreset == preset,
                    onSelect = { selectedPresetName = preset.name },
                    modifier = Modifier.weight(1f),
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

@Composable
private fun LiveWidgetShapePreview(
  config: WidgetStyleConfig,
  appThemeMode: AppThemeMode,
) {
  val expressiveShape: Shape = config.shapePreset.polygon.toShape()
  val resourceTokens =
    WidgetColorResolver.resolveResourcePalette(
      appThemeMode = appThemeMode,
      bgStyle = config.backgroundStyle,
      isOverdue = false,
    )

  // Reads the exact @ColorRes XML tokens (`@android:color/system_accent1_*` & `system_accent2_*`)
  val containerColor = colorResource(id = resourceTokens.containerRes)
  val onContainerColor = colorResource(id = resourceTokens.onContainerRes)
  val accentColor = colorResource(id = resourceTokens.accentRes)
  val chipBgColor = colorResource(id = resourceTokens.chipBgRes)
  val chipOnBgColor = colorResource(id = resourceTokens.chipOnBgRes)
  val borderColor =
    if (config.backgroundStyle == WidgetBackgroundStyle.PURE_BLACK_OLED) {
      MaterialTheme.colorScheme.outlineVariant
    } else {
      Color.Transparent
    }

  val previewSideDp = 180.dp
  val safeBoxDp = computeSafeBoxDp(config.shapePreset, previewSideDp)
  val isTightPreview = safeBoxDp < 106.dp

  ElevatedCard(
    shape = RoundedCornerShape(24.dp),
    colors =
      CardDefaults.elevatedCardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Live 2×2 Widget Preview • ${config.shapePreset.label}",
        style = MaterialTheme.typography.labelLarge,
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
      )

      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier
            .size(previewSideDp)
            .clip(expressiveShape)
            .background(containerColor, expressiveShape)
            .then(
              if (borderColor != Color.Transparent) {
                Modifier.border(1.5.dp, borderColor, expressiveShape)
              } else {
                Modifier
              },
            ),
      ) {
        Column(
          modifier = Modifier.size(safeBoxDp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = MedicationTypeIcons.imageVectorFor(MedicationIconType.CAPSULE),
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(if (isTightPreview) 18.dp else 20.dp),
          )

          val previewTimeText = LocalSystemDateTimeFormatter.current.formatTime("20:00")
          Text(
            text = previewTimeText,
            fontSize = if (isTightPreview) 26.sp else 28.sp,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Bold,
            color = onContainerColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
          )

          Text(
            text = AppFlavorConfig.formatItemCountShort(3),
            fontSize = if (isTightPreview) 11.sp else 12.sp,
            fontFamily = GoogleSansFlexFamily,
            fontWeight = FontWeight.Medium,
            color = onContainerColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          Spacer(modifier = Modifier.height(if (isTightPreview) 3.dp else 4.dp))

          Surface(
            shape = CircleShape,
            color = chipBgColor,
            contentColor = chipOnBgColor,
            modifier = Modifier.size(if (isTightPreview) 25.dp else 28.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Mark taken preview badge",
                modifier = Modifier.size(if (isTightPreview) 14.dp else 16.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ShapePresetGridCard(
  preset: WidgetShapePreset,
  selected: Boolean,
  onSelect: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val swatchShape = preset.polygon.toShape()
  val cardShape = RoundedCornerShape(18.dp)
  val containerColor =
    if (selected) {
      MaterialTheme.colorScheme.secondaryContainer
    } else {
      MaterialTheme.colorScheme.surfaceContainerLow
    }
  val contentColor =
    if (selected) {
      MaterialTheme.colorScheme.onSecondaryContainer
    } else {
      MaterialTheme.colorScheme.onSurfaceVariant
    }
  val border =
    if (selected) {
      BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
      BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

  Surface(
    shape = cardShape,
    color = containerColor,
    contentColor = contentColor,
    border = border,
    modifier =
      modifier
        .heightIn(min = 96.dp)
        .clip(cardShape)
        .selectable(
          selected = selected,
          onClick = onSelect,
          role = Role.RadioButton,
        )
        .semantics {
          contentDescription = "Widget shape preset: ${preset.label}"
          stateDescription = if (selected) "Selected" else "Not selected"
        },
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier
            .size(44.dp)
            .clip(swatchShape)
            .background(
              if (selected) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
              },
              swatchShape,
            ),
      ) {
        if (selected) {
          Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Text(
        text = preset.label,
        style = MaterialTheme.typography.labelMedium,
        fontFamily = GoogleSansFlexFamily,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = contentColor,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
