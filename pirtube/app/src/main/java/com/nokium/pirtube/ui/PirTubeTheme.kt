package com.nokium.pirtube.ui
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
private val Night=darkColorScheme(primary=Color(0xFFFF3340),onPrimary=Color.White,secondary=Color(0xFFFF6872),background=Color(0xFF090909),surface=Color(0xFF151515))
private val Day=lightColorScheme(primary=Color(0xFFB00020),secondary=Color(0xFF8C0015))
@Composable fun PirTubeTheme(dynamic:Boolean=true,content: @Composable () -> Unit) {
 val dark=isSystemInDarkTheme()
 val colors=if(dynamic&&android.os.Build.VERSION.SDK_INT>=31) { val c=androidx.compose.ui.platform.LocalContext.current;if(dark) androidx.compose.material3.dynamicDarkColorScheme(c) else androidx.compose.material3.dynamicLightColorScheme(c) } else if(dark) Night else Day
 MaterialTheme(colorScheme=colors,content=content)
}
