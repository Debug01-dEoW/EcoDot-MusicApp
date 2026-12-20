package com.example.ecodot.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

// ── ArtistBack (arrow_back_ios_new) ──
@Suppress("CheckReturnValue")
val SimpIcons.ArtistBack: ImageVector
  get() {
    if (_ArtistBack != null) {
      return _ArtistBack!!
    }
    _ArtistBack =
      ImageVector.Builder(
          name = "ArtistBack",
          defaultWidth = 24.dp,
          defaultHeight = 24.dp,
          viewportWidth = 24f,
          viewportHeight = 24f,
        )
        .apply {
          path(
            fill = SolidColor(Color.Black),
            fillAlpha = 1f,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
            pathFillType = PathFillType.Companion.NonZero,
          ) {
            moveTo(9.55f, 12f)
            lineToRelative(7.35f, 7.35f)
            quadToRelative(0.38f, 0.38f, 0.36f, 0.88f)
            reflectiveQuadTo(16.88f, 21.1f)
            reflectiveQuadTo(16f, 21.48f)
            reflectiveQuadTo(15.13f, 21.1f)
            lineTo(7.43f, 13.43f)
            quadTo(7.13f, 13.13f, 6.98f, 12.75f)
            reflectiveQuadTo(6.83f, 12f)
            reflectiveQuadTo(6.98f, 11.25f)
            reflectiveQuadTo(7.43f, 10.58f)
            lineToRelative(7.7f, -7.7f)
            quadTo(15.5f, 2.5f, 16.01f, 2.51f)
            quadTo(16.53f, 2.52f, 16.9f, 2.9f)
            reflectiveQuadToRelative(0.38f, 0.88f)
            reflectiveQuadTo(16.9f, 4.65f)
            lineTo(9.55f, 12f)
            close()
          }
        }
        .build()
    return _ArtistBack!!
  }

private var _ArtistBack: ImageVector? = null

// ── ArtistShare (ios_share) ──
@Suppress("CheckReturnValue")
val SimpIcons.ArtistShare: ImageVector
  get() {
    if (_ArtistShare != null) {
      return _ArtistShare!!
    }
    _ArtistShare =
      ImageVector.Builder(
          name = "ArtistShare",
          defaultWidth = 24.dp,
          defaultHeight = 24.dp,
          viewportWidth = 24f,
          viewportHeight = 24f,
        )
        .apply {
          path(
            fill = SolidColor(Color.Black),
            fillAlpha = 1f,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
            pathFillType = PathFillType.Companion.NonZero,
          ) {
            moveTo(6f, 22f)
            quadTo(5.18f, 22f, 4.59f, 21.41f)
            reflectiveQuadTo(4f, 20f)
            verticalLineTo(10f)
            quadTo(4f, 9.17f, 4.59f, 8.59f)
            reflectiveQuadTo(6f, 8f)
            horizontalLineTo(8f)
            quadTo(8.43f, 8f, 8.71f, 8.29f)
            reflectiveQuadTo(9f, 9f)
            quadTo(9f, 9.42f, 8.71f, 9.71f)
            reflectiveQuadTo(8f, 10f)
            horizontalLineTo(6f)
            verticalLineTo(20f)
            horizontalLineTo(18f)
            verticalLineTo(10f)
            horizontalLineTo(16f)
            quadTo(15.58f, 10f, 15.29f, 9.71f)
            reflectiveQuadTo(15f, 9f)
            quadTo(15f, 8.57f, 15.29f, 8.29f)
            reflectiveQuadTo(16f, 8f)
            horizontalLineToRelative(2f)
            quadToRelative(0.82f, 0f, 1.41f, 0.59f)
            reflectiveQuadTo(20f, 10f)
            verticalLineTo(20f)
            quadToRelative(0f, 0.82f, -0.59f, 1.41f)
            reflectiveQuadTo(18f, 22f)
            horizontalLineTo(6f)
            close()
            moveToRelative(5.29f, -6.29f)
            quadTo(11f, 15.43f, 11f, 15f)
            verticalLineTo(4.82f)
            lineToRelative(-0.9f, 0.9f)
            quadTo(9.8f, 6.02f, 9.4f, 6.01f)
            reflectiveQuadTo(8.7f, 5.7f)
            quadTo(8.43f, 5.4f, 8.41f, 5f)
            reflectiveQuadTo(8.7f, 4.3f)
            lineTo(11.3f, 1.7f)
            quadTo(11.45f, 1.55f, 11.63f, 1.49f)
            reflectiveQuadTo(12f, 1.42f)
            reflectiveQuadToRelative(0.38f, 0.06f)
            reflectiveQuadTo(12.7f, 1.7f)
            lineToRelative(2.6f, 2.6f)
            quadToRelative(0.28f, 0.28f, 0.28f, 0.69f)
            reflectiveQuadTo(15.3f, 5.7f)
            quadTo(15f, 6f, 14.59f, 6f)
            reflectiveQuadTo(13.88f, 5.7f)
            lineTo(13f, 4.82f)
            verticalLineTo(15f)
            quadToRelative(0f, 0.42f, -0.29f, 0.71f)
            reflectiveQuadTo(12f, 16f)
            reflectiveQuadTo(11.29f, 15.71f)
            close()
          }
        }
        .build()
    return _ArtistShare!!
  }

private var _ArtistShare: ImageVector? = null

// ── ArtistFollow (person_add) ──
@Suppress("CheckReturnValue")
val SimpIcons.ArtistFollow: ImageVector
  get() {
    if (_ArtistFollow != null) {
      return _ArtistFollow!!
    }
    _ArtistFollow =
      ImageVector.Builder(
          name = "ArtistFollow",
          defaultWidth = 24.dp,
          defaultHeight = 24.dp,
          viewportWidth = 24f,
          viewportHeight = 24f,
        )
        .apply {
          path(
            fill = SolidColor(Color.Black),
            fillAlpha = 1f,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
            pathFillType = PathFillType.Companion.NonZero,
          ) {
            moveTo(18f, 11f)
            horizontalLineTo(16f)
            quadToRelative(-0.42f, 0f, -0.71f, -0.29f)
            quadTo(15f, 10.43f, 15f, 10f)
            quadTo(15f, 9.57f, 15.29f, 9.29f)
            reflectiveQuadTo(16f, 9f)
            horizontalLineToRelative(2f)
            verticalLineTo(7f)
            quadTo(18f, 6.57f, 18.29f, 6.29f)
            reflectiveQuadTo(19f, 6f)
            reflectiveQuadToRelative(0.71f, 0.29f)
            reflectiveQuadTo(20f, 7f)
            verticalLineTo(9f)
            horizontalLineToRelative(2f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(23f, 10f)
            reflectiveQuadToRelative(-0.29f, 0.71f)
            reflectiveQuadTo(22f, 11f)
            horizontalLineTo(20f)
            verticalLineToRelative(2f)
            quadToRelative(0f, 0.42f, -0.29f, 0.71f)
            reflectiveQuadTo(19f, 14f)
            reflectiveQuadTo(18.29f, 13.71f)
            quadTo(18f, 13.43f, 18f, 13f)
            verticalLineTo(11f)
            close()
            moveTo(6.18f, 10.83f)
            quadTo(5f, 9.65f, 5f, 8f)
            reflectiveQuadTo(6.18f, 5.18f)
            reflectiveQuadTo(9f, 4f)
            reflectiveQuadToRelative(2.83f, 1.18f)
            reflectiveQuadTo(13f, 8f)
            reflectiveQuadToRelative(-1.17f, 2.82f)
            reflectiveQuadTo(9f, 12f)
            reflectiveQuadTo(6.18f, 10.83f)
            close()
            moveTo(1f, 18f)
            verticalLineTo(17.2f)
            quadTo(1f, 16.35f, 1.44f, 15.64f)
            quadTo(1.88f, 14.93f, 2.6f, 14.55f)
            quadTo(4.15f, 13.77f, 5.75f, 13.39f)
            reflectiveQuadTo(9f, 13f)
            reflectiveQuadToRelative(3.25f, 0.39f)
            reflectiveQuadToRelative(3.15f, 1.16f)
            quadToRelative(0.72f, 0.38f, 1.16f, 1.09f)
            reflectiveQuadTo(17f, 17.2f)
            verticalLineTo(18f)
            quadToRelative(0f, 0.82f, -0.59f, 1.41f)
            reflectiveQuadTo(15f, 20f)
            horizontalLineTo(3f)
            quadTo(2.18f, 20f, 1.59f, 19.41f)
            reflectiveQuadTo(1f, 18f)
            close()
            moveToRelative(2f, 0f)
            horizontalLineTo(15f)
            verticalLineTo(17.2f)
            quadToRelative(0f, -0.27f, -0.14f, -0.5f)
            quadTo(14.73f, 16.48f, 14.5f, 16.35f)
            quadTo(13.15f, 15.68f, 11.78f, 15.34f)
            reflectiveQuadTo(9f, 15f)
            reflectiveQuadTo(6.23f, 15.34f)
            reflectiveQuadTo(3.5f, 16.35f)
            quadTo(3.28f, 16.48f, 3.14f, 16.7f)
            quadTo(3f, 16.93f, 3f, 17.2f)
            verticalLineTo(18f)
            close()
            moveTo(10.41f, 9.41f)
            quadTo(11f, 8.82f, 11f, 8f)
            reflectiveQuadTo(10.41f, 6.59f)
            reflectiveQuadTo(9f, 6f)
            quadTo(8.18f, 6f, 7.59f, 6.59f)
            quadTo(7f, 7.18f, 7f, 8f)
            reflectiveQuadTo(7.59f, 9.41f)
            reflectiveQuadTo(9f, 10f)
            quadToRelative(0.83f, 0f, 1.41f, -0.59f)
            close()
            moveTo(9f, 8f)
            close()
            moveTo(9f, 18f)
            close()
          }
        }
        .build()
    return _ArtistFollow!!
  }

private var _ArtistFollow: ImageVector? = null

// ── ArtistFollowing (person_check) ──
@Suppress("CheckReturnValue")
val SimpIcons.ArtistFollowing: ImageVector
  get() {
    if (_ArtistFollowing != null) {
      return _ArtistFollowing!!
    }
    _ArtistFollowing =
      ImageVector.Builder(
          name = "ArtistFollowing",
          defaultWidth = 24.dp,
          defaultHeight = 24.dp,
          viewportWidth = 24f,
          viewportHeight = 24f,
        )
        .apply {
          path(
            fill = SolidColor(Color.Black),
            fillAlpha = 1f,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
            pathFillType = PathFillType.Companion.NonZero,
          ) {
            moveTo(17.55f, 9.17f)
            lineTo(21.08f, 5.63f)
            quadToRelative(0.3f, -0.3f, 0.71f, -0.3f)
            reflectiveQuadToRelative(0.71f, 0.3f)
            reflectiveQuadToRelative(0.3f, 0.71f)
            reflectiveQuadTo(22.5f, 7.05f)
            lineTo(18.25f, 11.3f)
            quadToRelative(-0.3f, 0.3f, -0.7f, 0.3f)
            reflectiveQuadToRelative(-0.7f, -0.3f)
            lineTo(14.73f, 9.17f)
            quadToRelative(-0.3f, -0.3f, -0.3f, -0.71f)
            reflectiveQuadToRelative(0.3f, -0.71f)
            reflectiveQuadToRelative(0.7f, -0.3f)
            reflectiveQuadToRelative(0.7f, 0.3f)
            lineToRelative(1.43f, 1.42f)
            close()
            moveTo(6.18f, 10.83f)
            quadTo(5f, 9.65f, 5f, 8f)
            reflectiveQuadTo(6.18f, 5.18f)
            reflectiveQuadTo(9f, 4f)
            reflectiveQuadToRelative(2.83f, 1.18f)
            reflectiveQuadTo(13f, 8f)
            reflectiveQuadToRelative(-1.17f, 2.82f)
            reflectiveQuadTo(9f, 12f)
            reflectiveQuadTo(6.18f, 10.83f)
            close()
            moveTo(1f, 18f)
            verticalLineTo(17.2f)
            quadTo(1f, 16.35f, 1.44f, 15.64f)
            quadTo(1.88f, 14.93f, 2.6f, 14.55f)
            quadTo(4.15f, 13.77f, 5.75f, 13.39f)
            reflectiveQuadTo(9f, 13f)
            reflectiveQuadToRelative(3.25f, 0.39f)
            reflectiveQuadToRelative(3.15f, 1.16f)
            quadToRelative(0.72f, 0.38f, 1.16f, 1.09f)
            reflectiveQuadTo(17f, 17.2f)
            verticalLineTo(18f)
            quadToRelative(0f, 0.82f, -0.59f, 1.41f)
            reflectiveQuadTo(15f, 20f)
            horizontalLineTo(3f)
            quadTo(2.18f, 20f, 1.59f, 19.41f)
            reflectiveQuadTo(1f, 18f)
            close()
          }
        }
        .build()
    return _ArtistFollowing!!
  }

private var _ArtistFollowing: ImageVector? = null

// ── ArtistRadio (podcasts) ──
@Suppress("CheckReturnValue")
val SimpIcons.ArtistRadio: ImageVector
  get() {
    if (_ArtistRadio != null) {
      return _ArtistRadio!!
    }
    _ArtistRadio =
      ImageVector.Builder(
          name = "ArtistRadio",
          defaultWidth = 24.dp,
          defaultHeight = 24.dp,
          viewportWidth = 24f,
          viewportHeight = 24f,
        )
        .apply {
          path(
            fill = SolidColor(Color.Black),
            fillAlpha = 1f,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
            pathFillType = PathFillType.Companion.NonZero,
          ) {
            moveTo(11f, 21f)
            verticalLineTo(13.73f)
            quadTo(10.55f, 13.45f, 10.28f, 13.01f)
            reflectiveQuadTo(10f, 12f)
            quadToRelative(0f, -0.83f, 0.59f, -1.41f)
            reflectiveQuadTo(12f, 10f)
            reflectiveQuadToRelative(1.41f, 0.59f)
            quadTo(14f, 11.18f, 14f, 12f)
            quadToRelative(0f, 0.57f, -0.27f, 1.02f)
            quadTo(13.45f, 13.48f, 13f, 13.73f)
            verticalLineTo(21f)
            quadToRelative(0f, 0.43f, -0.29f, 0.71f)
            reflectiveQuadTo(12f, 22f)
            reflectiveQuadTo(11.29f, 21.71f)
            quadTo(11f, 21.43f, 11f, 21f)
            close()
            moveTo(5.83f, 18.52f)
            quadToRelative(-0.3f, 0.3f, -0.72f, 0.3f)
            reflectiveQuadTo(4.4f, 18.5f)
            quadTo(3.28f, 17.18f, 2.64f, 15.53f)
            reflectiveQuadTo(2f, 12f)
            quadTo(2f, 9.92f, 2.79f, 8.1f)
            quadTo(3.58f, 6.27f, 4.93f, 4.93f)
            quadTo(6.28f, 3.57f, 8.1f, 2.79f)
            quadTo(9.93f, 2f, 12f, 2f)
            reflectiveQuadToRelative(3.9f, 0.79f)
            reflectiveQuadToRelative(3.17f, 2.14f)
            quadToRelative(1.35f, 1.35f, 2.14f, 3.17f)
            quadTo(22f, 9.92f, 22f, 12f)
            quadToRelative(0f, 1.88f, -0.64f, 3.53f)
            reflectiveQuadTo(19.6f, 18.5f)
            quadToRelative(-0.27f, 0.32f, -0.69f, 0.34f)
            reflectiveQuadTo(18.2f, 18.55f)
            quadToRelative(-0.27f, -0.28f, -0.27f, -0.7f)
            reflectiveQuadTo(18.2f, 17.1f)
            quadToRelative(0.85f, -1.05f, 1.33f, -2.35f)
            reflectiveQuadTo(20f, 12f)
            quadTo(20f, 8.65f, 17.68f, 6.32f)
            reflectiveQuadTo(12f, 4f)
            reflectiveQuadTo(6.33f, 6.32f)
            reflectiveQuadTo(4f, 12f)
            quadToRelative(0f, 1.45f, 0.48f, 2.74f)
            reflectiveQuadToRelative(1.35f, 2.34f)
            quadTo(6.1f, 17.4f, 6.11f, 17.81f)
            reflectiveQuadTo(5.83f, 18.52f)
            close()
            moveTo(8.65f, 15.7f)
            quadTo(8.35f, 16f, 7.93f, 16.01f)
            reflectiveQuadTo(7.25f, 15.68f)
            quadTo(6.68f, 14.9f, 6.34f, 13.98f)
            reflectiveQuadTo(6f, 12f)
            quadTo(6f, 9.5f, 7.75f, 7.75f)
            reflectiveQuadTo(12f, 6f)
            reflectiveQuadToRelative(4.25f, 1.75f)
            reflectiveQuadTo(18f, 12f)
            quadToRelative(0f, 1.05f, -0.34f, 1.99f)
            reflectiveQuadToRelative(-0.91f, 1.69f)
            quadTo(16.5f, 16f, 16.08f, 16.01f)
            reflectiveQuadTo(15.35f, 15.73f)
            quadToRelative(-0.28f, -0.28f, -0.29f, -0.7f)
            reflectiveQuadTo(15.3f, 14.25f)
            quadToRelative(0.32f, -0.5f, 0.51f, -1.06f)
            reflectiveQuadTo(16f, 12f)
            quadTo(16f, 10.35f, 14.83f, 9.17f)
            reflectiveQuadTo(12f, 8f)
            reflectiveQuadTo(9.18f, 9.17f)
            reflectiveQuadTo(8f, 12f)
            quadToRelative(0f, 0.65f, 0.19f, 1.2f)
            reflectiveQuadTo(8.7f, 14.25f)
            quadToRelative(0.25f, 0.35f, 0.24f, 0.76f)
            quadTo(8.93f, 15.43f, 8.65f, 15.7f)
            close()
          }
        }
        .build()
    return _ArtistRadio!!
  }

private var _ArtistRadio: ImageVector? = null

// ── ArtistMoreHoriz (more_horiz) ──
@Suppress("CheckReturnValue")
val SimpIcons.ArtistMoreHoriz: ImageVector
  get() {
    if (_ArtistMoreHoriz != null) {
      return _ArtistMoreHoriz!!
    }
    _ArtistMoreHoriz =
      ImageVector.Builder(
          name = "ArtistMoreHoriz",
          defaultWidth = 24.dp,
          defaultHeight = 24.dp,
          viewportWidth = 24f,
          viewportHeight = 24f,
        )
        .apply {
          path(
            fill = SolidColor(Color.Black),
            fillAlpha = 1f,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
            pathFillType = PathFillType.Companion.NonZero,
          ) {
            moveTo(6f, 14f)
            quadTo(5.18f, 14f, 4.59f, 13.41f)
            reflectiveQuadTo(4f, 12f)
            reflectiveQuadTo(4.59f, 10.59f)
            reflectiveQuadTo(6f, 10f)
            quadToRelative(0.83f, 0f, 1.41f, 0.59f)
            quadTo(8f, 11.18f, 8f, 12f)
            reflectiveQuadTo(7.41f, 13.41f)
            reflectiveQuadTo(6f, 14f)
            close()
            moveToRelative(6f, 0f)
            quadToRelative(-0.82f, 0f, -1.41f, -0.59f)
            reflectiveQuadTo(10f, 12f)
            reflectiveQuadToRelative(0.59f, -1.41f)
            reflectiveQuadTo(12f, 10f)
            reflectiveQuadToRelative(1.41f, 0.59f)
            quadTo(14f, 11.18f, 14f, 12f)
            reflectiveQuadToRelative(-0.59f, 1.41f)
            reflectiveQuadTo(12f, 14f)
            close()
            moveToRelative(6f, 0f)
            quadToRelative(-0.82f, 0f, -1.41f, -0.59f)
            reflectiveQuadTo(16f, 12f)
            reflectiveQuadToRelative(0.59f, -1.41f)
            reflectiveQuadTo(18f, 10f)
            reflectiveQuadToRelative(1.41f, 0.59f)
            quadTo(20f, 11.18f, 20f, 12f)
            reflectiveQuadToRelative(-0.59f, 1.41f)
            reflectiveQuadTo(18f, 14f)
            close()
          }
        }
        .build()
    return _ArtistMoreHoriz!!
  }

private var _ArtistMoreHoriz: ImageVector? = null

// ── ArtistExternalLink (open_in_new) ──
@Suppress("CheckReturnValue")
val SimpIcons.ArtistExternalLink: ImageVector
  get() {
    if (_ArtistExternalLink != null) {
      return _ArtistExternalLink!!
    }
    _ArtistExternalLink =
      ImageVector.Builder(
          name = "ArtistExternalLink",
          defaultWidth = 24.dp,
          defaultHeight = 24.dp,
          viewportWidth = 24f,
          viewportHeight = 24f,
        )
        .apply {
          path(
            fill = SolidColor(Color.Black),
            fillAlpha = 1f,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
            pathFillType = PathFillType.Companion.NonZero,
          ) {
            moveTo(5f, 21f)
            quadTo(4.18f, 21f, 3.59f, 20.41f)
            reflectiveQuadTo(3f, 19f)
            verticalLineTo(5f)
            quadTo(3f, 4.17f, 3.59f, 3.59f)
            reflectiveQuadTo(5f, 3f)
            horizontalLineToRelative(6f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(12f, 4f)
            quadToRelative(0f, 0.42f, -0.29f, 0.71f)
            reflectiveQuadTo(11f, 5f)
            horizontalLineTo(5f)
            verticalLineTo(19f)
            horizontalLineTo(19f)
            verticalLineTo(13f)
            quadToRelative(0f, -0.43f, 0.29f, -0.71f)
            reflectiveQuadTo(20f, 12f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(21f, 13f)
            verticalLineToRelative(6f)
            quadToRelative(0f, 0.82f, -0.59f, 1.41f)
            reflectiveQuadTo(19f, 21f)
            horizontalLineTo(5f)
            close()
            moveTo(19f, 6.4f)
            lineTo(10.4f, 15f)
            quadToRelative(-0.28f, 0.28f, -0.7f, 0.28f)
            reflectiveQuadTo(9f, 15f)
            reflectiveQuadTo(8.73f, 14.3f)
            quadTo(8.73f, 13.88f, 9f, 13.6f)
            lineTo(17.6f, 5f)
            horizontalLineTo(15f)
            quadTo(14.58f, 5f, 14.29f, 4.71f)
            reflectiveQuadTo(14f, 4f)
            quadTo(14f, 3.57f, 14.29f, 3.29f)
            reflectiveQuadTo(15f, 3f)
            horizontalLineToRelative(5f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(21f, 4f)
            verticalLineTo(9f)
            quadToRelative(0f, 0.42f, -0.29f, 0.71f)
            reflectiveQuadTo(20f, 10f)
            reflectiveQuadTo(19.29f, 9.71f)
            reflectiveQuadTo(19f, 9f)
            verticalLineTo(6.4f)
            close()
          }
        }
        .build()
    return _ArtistExternalLink!!
  }

private var _ArtistExternalLink: ImageVector? = null

