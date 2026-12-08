package com.wtfuck.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wtfuck.app.datos.EtiquetasMiembro
import com.wtfuck.app.ui.theme.*

/**
 * Poner, cambiar o quitar mi etiqueta en un grupo. Ver `datos.EtiquetasMiembro`.
 *
 * Dice cuándo la verán los demás —desde mi próximo mensaje— porque no hay
 * aviso aparte: prometer que "ya se ve" sería mentir hasta que escriba.
 */
@Composable
fun DialogoMiEtiqueta(
    actual: String,
    onGuardar: (String) -> Unit,
    onCerrar: () -> Unit,
) {
    var texto by remember(actual) { mutableStateOf(actual) }
    val usados = texto.codePointCount(0, texto.length)
    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = BgElev,
        icon = { Icon(Icons.Filled.Sell, null, tint = Cian) },
        title = { Text("Mi etiqueta en el grupo", color = TextoPrimario) },
        text = {
            Column {
                Text(
                    "Una palabra o frase corta que se ve junto a tu nombre: " +
                        "\"Diseño\", \"Mamá de Lucas\", \"Tesorería\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextoSecundario,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = texto,
                    onValueChange = { nuevo ->
                        // Sin saltos de línea y con tope, contando por código
                        // para no partir un emoji a la mitad.
                        val plano = nuevo.replace('\n', ' ')
                        if (plano.codePointCount(0, plano.length) <= EtiquetasMiembro.MAX) texto = plano
                    },
                    singleLine = true,
                    placeholder = { Text("Sin etiqueta", color = TextoTerciario) },
                    supportingText = {
                        Text("$usados/${EtiquetasMiembro.MAX}", color = TextoTerciario)
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Cian,
                        unfocusedBorderColor = Slate,
                        focusedTextColor = TextoPrimario,
                        unfocusedTextColor = TextoPrimario,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "La verán desde tu próximo mensaje en el grupo. En la web todavía no se ve.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextoTerciario,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onGuardar(texto) }) { Text("Guardar", color = Cian) }
        },
        dismissButton = {
            Row {
                if (actual.isNotBlank()) {
                    TextButton(onClick = { onGuardar("") }) { Text("Quitar", color = Coral) }
                }
                TextButton(onClick = onCerrar) { Text("Cancelar", color = TextoSecundario) }
            }
        },
    )
}
