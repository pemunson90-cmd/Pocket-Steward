package com.pocketsteward.app.ui.browser

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The few file-manager icons the bundled core icon set lacks. Shapes are the
 * standard Material ones (Apache 2.0), drawn here so the app does not have to
 * carry the whole extended icon library for six glyphs.
 */
internal object BrowserIcons {
    val Copy: ImageVector by lazy {
        icon(
            "Copy",
            "M16,1H4C2.9,1 2,1.9 2,3v14h2V3h12V1z" +
                "M19,5H8C6.9,5 6,5.9 6,7v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2V7C21,5.9 20.1,5 19,5z" +
                "M19,21H8V7h11V21z",
        )
    }
    val MoveTo: ImageVector by lazy {
        icon(
            "MoveTo",
            "M20,6h-8l-2,-2H4C2.9,4 2,4.9 2,6v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V8C22,6.9 21.1,6 20,6z" +
                "M14,18v-3h-4v-4h4V8l5,5L14,18z",
        )
    }
    val NewFolder: ImageVector by lazy {
        icon(
            "NewFolder",
            "M20,6h-8l-2,-2H4C2.89,4 2.01,4.89 2.01,6L2,18c0,1.11 0.89,2 2,2h16c1.11,0 2,-0.89 2,-2V8C22,6.89 21.11,6 20,6z" +
                "M19,14h-3v3h-2v-3h-3v-2h3V9h2v3h3V14z",
        )
    }
    val Zip: ImageVector by lazy {
        icon(
            "Zip",
            "M20.54,5.23l-1.39,-1.68C18.88,3.21 18.47,3 18,3H6C5.53,3 5.12,3.21 4.84,3.55L3.46,5.23C3.17,5.57 3,6.02 3,6.5V19" +
                "c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V6.5C21,6.02 20.83,5.57 20.54,5.23z" +
                "M12,17.5L6.5,12H10v-2h4v2h3.5L12,17.5z" +
                "M5.12,5l0.81,-1h12l0.94,1H5.12z",
        )
    }
    val Unzip: ImageVector by lazy {
        icon(
            "Unzip",
            "M20.55,5.22l-1.39,-1.68C18.88,3.21 18.47,3 18,3H6C5.53,3 5.12,3.21 4.85,3.55L3.46,5.22C3.17,5.57 3,6.01 3,6.5V19" +
                "c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2V6.5C21,6.01 20.83,5.57 20.55,5.22z" +
                "M12,9.5l5.5,5.5H14v2h-4v-2H6.5L12,9.5z" +
                "M5.12,5l0.82,-1h12l0.93,1H5.12z",
        )
    }
    val Drive: ImageVector by lazy {
        icon(
            "Drive",
            "M18,2h-8L4.02,8L4,20c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V4C20,2.9 19.1,2 18,2z" +
                "M12,8h-2V4h2V8z" +
                "M15,8h-2V4h2V8z" +
                "M18,8h-2V4h2V8z",
        )
    }

    private fun icon(name: String, path: String): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            .build()
}
