package com.wtfuck.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtfuck.app.BuildConfig
import com.wtfuck.app.ui.theme.*

/**
 * Novedades: qué cambió en cada versión, contado para quien usa la app.
 *
 * ## Por qué existe, y por qué el texto no es el de los commits
 *
 * A quien instala la app no le sirve "strippear las nativas bajó el APK de 162
 * a 26 MB": le sirve "la app pesa mucho menos". El registro de cambios tecnico
 * ya vive en git y en `docs/06-HOJA-DE-RUTA.md`; esto es la otra cara, la que
 * responde "¿y esto en qué me cambia a mí?".
 *
 * ## Por qué va en la app y no en una web
 *
 * Porque el APK se reparte fuera de una tienda: no hay una ficha de Play Store
 * donde leer "qué hay de nuevo". Si no esta aqui, no esta en ningun lado que la
 * persona vaya a mirar.
 *
 * ## Por qué el historial es una lista en el codigo y no algo que baja del server
 *
 * Cada version de la app trae SUS novedades: son las de ese APK, no las del
 * servidor. Meterlas en el binario las ata a la version correcta —la 0.3.0
 * nunca puede mostrar novedades de una 0.4.0 que este aparato no tiene— y evita
 * una llamada de red para algo que ya se conoce al compilar.
 */

/** El tipo de cambio, con su etiqueta. El color lo pone [colorDe], que respeta el tema. */
enum class TipoCambio(val etiqueta: String) {
    NUEVO("Nuevo"),
    MEJORA("Mejora"),
    SEGURIDAD("Seguridad"),
    ARREGLO("Corrección"),
}

/**
 * El color de cada tipo. Se resuelve aqui y no en el enum porque los colores del
 * tema (`Cian`, `Ambar`...) dependen de si esta en claro u oscuro, y un valor
 * fijo en el enum se congelaria con el tema que hubiera al cargar la clase.
 *
 * Seguridad en ambar: es lo que mas conviene que se note. Nuevo en cian —el
 * color de la marca— para lo que suma; correccion en coral, el mismo rojo de los
 * errores en el resto de la app; mejora en un tono neutro, que no compite.
 */
private fun colorDe(t: TipoCambio): Color = when (t) {
    TipoCambio.NUEVO -> Cian
    TipoCambio.MEJORA -> Slate
    TipoCambio.SEGURIDAD -> Ambar
    TipoCambio.ARREGLO -> Coral
}

data class Cambio(val tipo: TipoCambio, val texto: String)

data class NotasVersion(val version: String, val fecha: String, val cambios: List<Cambio>)

/**
 * El historial, de lo mas nuevo a lo mas viejo.
 *
 * Al agregar una version: se anota ARRIBA, con la fecha del dia que se publica,
 * y en frases de lo que la persona NOTA —no de lo que se toco por dentro—.
 *
 * ## Como numerar (semver)
 *
 * El numero tiene tres partes: MAYOR.MENOR.PARCHE (p.ej. 0.5.1).
 *
 *  - **Mejora o arreglo** —una funcion nueva, un fix, un pulido, un detalle—:
 *    sube el ULTIMO. 0.11.0 -> 0.11.1 -> 0.11.2. La mayoria de las versiones
 *    son de estas; el numero del medio no deberia subir rapido.
 *  - **Cambio grande** —un MODULO nuevo, una reescritura, algo que cambia la
 *    app de fondo—: solo ahi sube el DEL MEDIO y el ultimo vuelve a 0.
 *    0.11.7 -> 0.12.0.
 *
 * El primer numero (0.x) se queda en 0 hasta que la app se considere
 * terminada; ahi pasa a 1.0.0.
 */
object Novedades {
    val historial: List<NotasVersion> = listOf(
        NotasVersion(
            version = "0.12.16",
            fecha = "10/12/2026",
            cambios = listOf(
                Cambio(TipoCambio.MEJORA, "En el teléfono, los botones de la llamada ya no se amontonan en una fila: Reaccionar y Levantar la mano pasan a los lados de Colgar. En la tablet, con espacio de sobra, siguen todos en una fila."),
            ),
        ),
        NotasVersion(
            version = "0.12.15",
            fecha = "10/12/2026",
            cambios = listOf(
                Cambio(TipoCambio.SEGURIDAD, "Mi cuenta › Actividad de la cuenta ahora muestra cuándo se abre una consola de administración con tu cuenta. Antes ese registro se perdía en el servidor y no llegaba a verse: si no fuiste tú, ahora lo notas."),
                Cambio(TipoCambio.MEJORA, "En Actividad de la cuenta, generar tu código de recuperación y usarlo aparecen con su nombre y no como un texto técnico."),
                Cambio(TipoCambio.ARREGLO, "Si cerrabas el aviso de versión nueva sin querer, no había forma de actualizar. Ahora Perfil › Buscar actualización abre el aviso para actualizar cuando hay una nueva (aunque antes hayas dicho \"Ahora no\"); si no hay nada, solo te dice que ya tienes la última."),
                Cambio(TipoCambio.ARREGLO, "Si cancelas la confirmación de Android al instalar, el aviso te dice que la cancelaste y que puedes volver a pulsar Actualizar, en lugar de un mensaje técnico en inglés."),
                Cambio(TipoCambio.ARREGLO, "En una llamada, cada botón (silenciar, altavoz, cámara, levantar la mano) volvía a sacar la notificación de \"Videollamada en curso\" encima de la pantalla, y la llamada se sentía pesada. Ahora la notificación aparece una vez y solo cambia cuando cambia la llamada."),
            ),
        ),
        NotasVersion(
            version = "0.12.14",
            fecha = "09/12/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Tarjeta de contexto: cuando te escribe alguien que no está en tus contactos, arriba del chat ves si tienen grupos en común, cómo llegó a ti (tu enlace, tu clave de usuario, un grupo o tu @usuario), si su nombre se parece al de uno de tus contactos (la suplantación más común) y qué tan nueva es su cuenta. Desde ahí puedes agregarlo, bloquearlo o denunciarlo. Desaparece cuando le contestas o lo agendas."),
                Cambio(TipoCambio.NUEVO, "Aviso de posibles estafas: si alguien que no está en tus contactos te pide un código, dinero, instalar algo o te ofrece una inversión, el chat muestra arriba \"Cuidado: puede ser una estafa\" con el motivo y los botones para bloquear, denunciar o marcarlo como de confianza."),
                Cambio(TipoCambio.SEGURIDAD, "Vincular un navegador: antes de generar el código, la app te pregunta si el aparato es tuyo y lo tienes delante, y te recuerda que nadie legítimo te lo pide. Cuando se vincula uno nuevo, tus otros aparatos reciben una notificación con su nombre para que lo revoques si no fuiste tú. El aviso de estafas también reconoce \"pásame el código de vinculación\" y \"mándame captura del QR\"."),
                Cambio(TipoCambio.SEGURIDAD, "Antes de compartir tu pantalla en una llamada con alguien que no está en tus contactos, la app te avisa: es el último paso de las estafas de falso soporte, porque así ven tus códigos y tus notificaciones. Puedes compartir igual; la decisión no sale de tu teléfono."),
                Cambio(TipoCambio.SEGURIDAD, "El aviso de estafas revisa los mensajes en tu teléfono, después de descifrarlos: ningún mensaje ni resultado sale de ahí. Viene encendido y se apaga en Privacidad › Este aparato."),
                Cambio(TipoCambio.SEGURIDAD, "Los grupos en común y el parecido se calculan en tu teléfono, sin leer ningún mensaje. Del servidor solo llegan dos datos: qué tan nueva es la cuenta, en tramos (esta semana, este mes…) y nunca la fecha, y solo de quien te escribió; y cómo llegó a ti, que el servidor comprueba al abrirse el chat (no lo que diga la otra persona) y solo te cuenta a ti, no a quien lo abrió."),
                Cambio(TipoCambio.MEJORA, "Cabecera nueva en Chats: el nombre va centrado, tu foto y el menú son botones redondos a los lados y la cabecera ya no tiene una barra de otro color encima de la lista."),
                Cambio(TipoCambio.MEJORA, "Los filtros Todos, No leídos y Grupos ahora son píldoras, y cada una muestra aparte cuántos chats tiene."),
                Cambio(TipoCambio.MEJORA, "El botón para crear (conversación, grupo, canal…) ya no lleva la palabra \"Nuevo\": es un botón redondo con el ícono, abajo a la derecha."),
            ),
        ),
        NotasVersion(
            version = "0.12.13",
            fecha = "08/12/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Pedir la ubicación: en un chat, Adjuntar → Ubicación → \"Pedir su ubicación\". A la otra persona le llega un mensaje con el botón \"Compartir mi ubicación\", que abre la misma hoja de siempre (una vez o en tiempo real)."),
                Cambio(TipoCambio.SEGURIDAD, "Pedir no comparte nada solo: la ubicación sale únicamente si quien la recibe toca enviar. El pedido viaja cifrado como cualquier mensaje."),
                Cambio(TipoCambio.MEJORA, "\"Editar\" ya no aparece en mensajes que son tarjetas (ubicación, encuesta, llamada programada): ahí editar no cambiaba nada de lo que se veía."),
                Cambio(TipoCambio.NUEVO, "Clave de usuario, en Privacidad: si la activas, quien todavía no tiene un chat contigo necesita tu clave (4 a 6 letras o números) para escribirte buscándote por tu usuario. Tus chats de siempre y tu enlace de contacto no cambian. Al abrir un chat con alguien que la usa, la app te la pide."),
                Cambio(TipoCambio.SEGURIDAD, "La clave se guarda en el servidor solo como huella, nunca en claro, y adivinarla tiene un límite de intentos por día. No abre nada que tu privacidad ya cierre."),
                Cambio(TipoCambio.NUEVO, "Traducir antes de enviar: mantén pulsado el botón de enviar, elige el idioma, revisa o corrige la traducción y decide si mandas esa o tu original. Se hace en tu teléfono, nunca en internet, y recuerda el idioma de cada chat. Depende de que tu teléfono tenga ese idioma descargado."),
                Cambio(TipoCambio.NUEVO, "Estados arriba de tus chats: cuando tus contactos publican un estado, aparece una barra de anillos arriba de la lista; lo que no viste va primero. Si prefieres solo chats, apágala en Perfil → Apariencia; los estados siguen en Social."),
                Cambio(TipoCambio.NUEVO, "Borradores de estados: si empiezas un estado y sales sin publicar, puedes guardarlo. Queda solo en este teléfono y se borra solo a los 7 días; la próxima vez que abras el editor lo retomas o lo descartas."),
            ),
        ),
        NotasVersion(
            version = "0.12.12",
            fecha = "08/12/2026",
            cambios = listOf(
                Cambio(TipoCambio.MEJORA, "En una videollamada, si la otra persona apaga la cámara ves su foto y \"Apagó la cámara\", en vez de una pantalla negra. En grupo, su recuadro muestra su inicial."),
                Cambio(TipoCambio.ARREGLO, "Tu propio video, la ventanita de arriba a la derecha, no se veía en las videollamadas: quedaba tapado por el de la otra persona."),
            ),
        ),
        NotasVersion(
            version = "0.12.11",
            fecha = "08/12/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Reacciones en las llamadas: toca la carita y elige un emoji; sube por la pantalla de todos con tu nombre. También puedes levantar la mano para pedir la palabra, y se ve quién la levantó primero."),
                Cambio(TipoCambio.NUEVO, "Llamadas programadas: en Adjuntar → Llamada, elige título, día, hora y si es de voz o video. Llega como una tarjeta con \"Avisarme antes\" y, a la hora, \"Llamar ahora\"."),
                Cambio(TipoCambio.SEGURIDAD, "Las reacciones y la mano viajan directo entre los teléfonos de la llamada, por el mismo canal cifrado que la voz: el servidor no se entera."),
                Cambio(TipoCambio.MEJORA, "Los recordatorios y los mensajes programados llegan más a tiempo: antes Android podía retrasarlos bastante cuando faltaba mucho; ahora, como mucho unos minutos."),
            ),
        ),
        NotasVersion(
            version = "0.12.10",
            fecha = "08/12/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Etiquetas en los grupos: en el menú del grupo, \"Mi etiqueta en el grupo\". Escribe algo corto —\"Diseño\", \"Mamá de Lucas\"— y los demás lo verán junto a tu nombre en tus mensajes y en la lista de miembros. Cada quien pone la suya."),
                Cambio(TipoCambio.SEGURIDAD, "La etiqueta viaja cifrada dentro de tus mensajes: el servidor no la conoce. Por eso los demás la ven desde tu próximo mensaje en el grupo. La web todavía no la muestra."),
            ),
        ),
        NotasVersion(
            version = "0.12.9",
            fecha = "08/12/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Menciones en los estados: al crear uno, toca @ y elige a quién mencionar entre quienes lo van a ver. Les llega un aviso, y quienes miren el estado ven a quién mencionaste."),
                Cambio(TipoCambio.MEJORA, "Reaccionar a un estado ya no lo cierra: el emoji queda marcado y puedes seguir mirando. Quien lo publicó ve las reacciones junto a las vistas y, en \"Quién la vio\", el emoji de cada persona."),
            ),
        ),
        NotasVersion(
            version = "0.12.8",
            fecha = "07/12/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Privacidad avanzada, en el menú de cada chat: cuando está activada, nadie en ese chat puede exportar la conversación ni capturar o grabar la pantalla con el chat abierto. Cualquiera del chat puede activarla o quitarla, y queda escrito quién lo hizo."),
                Cambio(TipoCambio.SEGURIDAD, "La privacidad avanzada viaja cifrada como cualquier mensaje: el servidor no sabe qué chats la tienen. La web y las versiones viejas no la aplican; ven un mensaje que lo cuenta."),
            ),
        ),
        NotasVersion(
            version = "0.12.7",
            fecha = "07/12/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Fotos y videos en HD: al enviar, toca \"HD\". La foto va sin reducir y el video a 1080p. Sin HD, los videos ahora salen comprimidos a 720p y pesan mucho menos."),
                Cambio(TipoCambio.NUEVO, "Escanear documentos: en Adjuntar → Escanear, saca una foto del papel, ajusta las cuatro esquinas y se envía como PDF. Puedes juntar varias páginas y elegir color, grises o blanco y negro."),
                Cambio(TipoCambio.MEJORA, "Un video que no cabía por pesar demasiado ahora se comprime para que quepa. Mientras se comprime, la burbuja muestra el avance."),
                Cambio(TipoCambio.SEGURIDAD, "Las fotos que salen sin reducir ya no llevan la ubicación donde se sacaron, y los videos comprimidos tampoco."),
            ),
        ),
        NotasVersion(
            version = "0.12.6",
            fecha = "07/12/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Hilos de respuestas: debajo de un mensaje que recibió respuestas aparece \"3 respuestas\". Tócalo y las ves todas juntas, también las respuestas a esas respuestas."),
                Cambio(TipoCambio.NUEVO, "Buscar por fecha: en \"Buscar en el chat\", el calendario te lleva al primer mensaje del día que elijas. Si ese día no hubo mensajes, te lleva al siguiente que sí tiene."),
                Cambio(TipoCambio.NUEVO, "Silenciar llamadas de desconocidos, en Privacidad: si te llama alguien que no está en tus contactos y a quien nunca le escribiste, no suena y te llega un aviso sin sonido. Las llamadas de tus grupos suenan siempre."),
                Cambio(TipoCambio.SEGURIDAD, "Se actualizó la biblioteca de cifrado (libsignal) con arreglos de seguridad. Tus chats siguen funcionando con quien todavía no actualizó."),
            ),
        ),
        NotasVersion(
            version = "0.12.5",
            fecha = "23/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Tu opinión: desde Perfil puedes mandarle al equipo sugerencias o errores y ver su respuesta. No va cifrada; la pantalla lo avisa antes de enviar."),
                Cambio(TipoCambio.MEJORA, "Editar un mensaje ahora solo se puede durante su primer día. Pasado ese plazo la opción deja de aparecer."),
            ),
        ),
        NotasVersion(
            version = "0.12.4",
            fecha = "19/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.MEJORA, "Panel de moderación (solo moderadores): las herramientas pasan de íconos apretados en la barra a una grilla de tarjetas tipo dashboard, que en el teléfono se usa mucho mejor."),
                Cambio(TipoCambio.NUEVO, "Panel de moderación: tocar la tarjeta \"Suspendidos\" abre la lista de suspendidos vigentes (con hasta cuándo y el motivo), y desde ahí se puede quitar la suspensión o cambiarle el tiempo."),
            ),
        ),
        NotasVersion(
            version = "0.12.3",
            fecha = "14/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Botones de menú en los chats: los bots ahora pueden mostrarte opciones tocables (como el teclado de Telegram). Tocas una y se envía como tu mensaje; el bot responde. Todo sigue cifrado de punta a punta. Pruébalo escribiéndole a @rootbot."),
                Cambio(TipoCambio.ARREGLO, "Mensaje fijado: tocar la barra de \"mensaje fijado\" ahora te lleva al mensaje y lo resalta un momento."),
            ),
        ),
        NotasVersion(
            version = "0.12.2",
            fecha = "12/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Mis bots: ahora el bot de recepción puede crear bots por vos. Generás un código de autorización, se lo pegás al bot (/autorizar) y le pedís /crearbot y /misbots. Solo crear y listar (nunca borrar), vale 24 horas y lo revocás cuando quieras."),
            ),
        ),
        NotasVersion(
            version = "0.12.1",
            fecha = "11/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.ARREGLO, "Notas de voz: ahora se graban completas aunque se apague la pantalla. Antes, si la pantalla se suspendía, la nota seguía grabando pero sin tu voz (en silencio). Mientras grabás, la pantalla no se apaga sola y el micrófono sigue activo aunque la bloquees."),
            ),
        ),
        NotasVersion(
            version = "0.12.0",
            fecha = "08/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Mis bots (en Perfil): creá hasta 3 bots para automatizar o responder. Cada bot es una cuenta cifrada que corrés en tu propio servidor (Lambda, EC2, una VM) con el código que te damos; lo que hablás con un bot va cifrado igual que todo."),
            ),
        ),
        NotasVersion(
            version = "0.11.3",
            fecha = "08/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "En adjuntar (📎) ahora podés sacar una foto con la cámara y enviarla, no solo elegir de la galería. La foto pasa por el editor antes de mandarse, para que la recortes o la retoques."),
            ),
        ),
        NotasVersion(
            version = "0.11.2",
            fecha = "08/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.MEJORA, "Aviso para activar la copia de seguridad: tus mensajes viven solo en el teléfono, y una copia es la única forma de no perderlos si lo cambiás, reinstalás la app o recuperás la cuenta."),
                Cambio(TipoCambio.SEGURIDAD, "Al recuperar la contraseña, un aviso claro para que no borres el historial por error (no desinstalar ni usar \"Perdí mi teléfono\")."),
            ),
        ),
        NotasVersion(
            version = "0.11.1",
            fecha = "08/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Recuperar la contraseña sin SMS ni correo: un administrador puede generarte un enlace de un solo uso. Lo abrís (en la web o en la app) y elegís una contraseña nueva."),
            ),
        ),
        NotasVersion(
            version = "0.11.0",
            fecha = "07/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Recuperación con frase: al crear tu código de recuperación podés elegir también una frase. Con esa frase recuperás la cuenta en un teléfono nuevo, sin tener el papel a mano."),
                Cambio(TipoCambio.SEGURIDAD, "La frase cifra tu código en este teléfono y solo se guarda el resultado; el servidor nunca ve tu frase ni tu código. El código de papel sigue funcionando igual."),
            ),
        ),
        NotasVersion(
            version = "0.10.0",
            fecha = "07/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Panel de administración: desde la ficha de un usuario, un administrador puede editar su nombre y estado, quitarle la foto de perfil y cambiar su nivel de staff."),
            ),
        ),
        NotasVersion(
            version = "0.9.0",
            fecha = "07/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Los grupos y los canales ya pueden tener foto. Los administradores la cambian tocando la imagen en la info del grupo o del canal."),
                Cambio(TipoCambio.NUEVO, "Al publicar en un canal elegís con qué nombre aparece cada publicación: con el nombre del canal o con tu usuario."),
                Cambio(TipoCambio.MEJORA, "Cuando un administrador cambia el rol de alguien, queda escrito en el grupo: \"@fulano ahora es Administrador\"."),
                Cambio(TipoCambio.ARREGLO, "La info del grupo ya no muestra a la misma persona repetida cuando tiene varios dispositivos."),
            ),
        ),
        NotasVersion(
            version = "0.8.1",
            fecha = "05/11/2026",
            cambios = listOf(
                Cambio(TipoCambio.MEJORA, "Ahora podés ampliar las fotos del chat: pellizcá para hacer zoom, arrastrá para moverte y tocá dos veces para acercar."),
            ),
        ),
        NotasVersion(
            version = "0.8.0",
            fecha = "09/10/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Panel de administración: nueva sección \"Alcances\" para aprobar o rechazar los objetivos que un bot de auditoría pide escanear. Solo administradores."),
                Cambio(TipoCambio.SEGURIDAD, "Un bot de herramientas solo puede auditar un objetivo después de que un administrador lo apruebe desde el panel: dos personas distintas tienen que estar de acuerdo antes de tocar nada."),
            ),
        ),
        NotasVersion(
            version = "0.7.0",
            fecha = "08/10/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Versión web: usa tu cuenta en el navegador de tu computadora. Se vincula desde Dispositivos con un código, y la puedes revocar cuando quieras."),
                Cambio(TipoCambio.NUEVO, "Invitar a alguien, en Perfil: para amigos con iPhone o sin Android. Con tu invitación crean su cuenta en la versión web y la instalan en su pantalla de inicio como una app más. Cada invitación sirve una vez y vence en 7 días."),
                Cambio(TipoCambio.MEJORA, "En Dispositivos, los navegadores vinculados se ven con su propio ícono."),
                Cambio(TipoCambio.SEGURIDAD, "Al registrarte, vincular o recuperar la cuenta, el chip de seguridad del teléfono firma una prueba de que es la app original y un sistema sin modificar. Así el servidor puede frenar las cuentas creadas por programas que se hacen pasar por la app."),
            ),
        ),
        NotasVersion(
            version = "0.6.4",
            fecha = "06/10/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Bloqueados, en Privacidad: a quiénes bloqueaste y desbloquearlos. También desde su perfil, que ahora dice si lo bloqueaste."),
                Cambio(TipoCambio.MEJORA, "Modo cerca sin emparejar: con Android 12 o más nuevo te encuentras por Bluetooth con tus contactos sin pasar por los ajustes. Solo te reconoce quien tiene tu clave de cercanía, que viaja sola en tus chats directos; para cualquier otro, tu teléfono es un número que cambia cada cuarto de hora."),
                Cambio(TipoCambio.MEJORA, "Modo cerca con varias personas a la vez, hasta cuatro: para un grupo en la misma sala."),
                Cambio(TipoCambio.SEGURIDAD, "El enlace del modo cerca va cifrado y autenticado con las claves de tus chats, y estrena claves en cada conexión."),
                Cambio(TipoCambio.SEGURIDAD, "Al bloquear a alguien cambia tu clave de cercanía: deja de reconocerte por Bluetooth, y el enlace con esa persona se corta si estaba abierto."),
                Cambio(TipoCambio.MEJORA, "El botón Nuevo de la lista de chats estrena ícono, a tono con el nombre de la app."),
                Cambio(TipoCambio.ARREGLO, "No se podía bloquear a alguien con quien tienes un chat si se ocultaba de la búsqueda, ni desbloquear a quien se ocultaba. Ya se puede."),
            ),
        ),
        NotasVersion(
            version = "0.6.3",
            fecha = "05/10/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Nota para mí: un chat solo tuyo para apuntar y reenviarte cosas. Aparece en todos tus aparatos y va cifrada como cualquier chat. Está en Nuevo."),
                Cambio(TipoCambio.NUEVO, "Reenviar ahora te deja elegir a qué chats (hasta 5), y las fotos y archivos se reenvían enteros."),
                Cambio(TipoCambio.NUEVO, "Responder y marcar como leído desde la notificación."),
                Cambio(TipoCambio.NUEVO, "Formato de texto: *negrita*, _cursiva_, ~tachado~, `código` y ||spoiler||, que se toca para verlo."),
                Cambio(TipoCambio.NUEVO, "Vista previa de enlaces, armada por tu teléfono: quien recibe no visita nada y el servidor no sabe qué enlace mandaste. Se apaga en Privacidad."),
                Cambio(TipoCambio.NUEVO, "Ver una vez para fotos y videos: se abren una sola vez, con las capturas de pantalla bloqueadas, y se borran al cerrarlas."),
                Cambio(TipoCambio.NUEVO, "Mensajes programados: mantén pulsado el botón de enviar y elige la hora. Salen desde tu teléfono."),
                Cambio(TipoCambio.NUEVO, "Enviar sin sonido, en el mismo menú: le llega, pero su teléfono no suena."),
                Cambio(TipoCambio.NUEVO, "Proteger un chat con tu huella o tu PIN: no se ve en la lista, ni en el buscador, ni en las notificaciones."),
                Cambio(TipoCambio.NUEVO, "Carpetas de chats, como pestañas propias. Viven solo en tu teléfono."),
                Cambio(TipoCambio.NUEVO, "En un grupo, \"Info\" en tus mensajes te dice quién lo recibió y quién lo leyó."),
                Cambio(TipoCambio.NUEVO, "Videonotas: mensajes de video en un círculo, desde Adjuntar."),
                Cambio(TipoCambio.NUEVO, "Transcribir notas de voz y traducir mensajes, siempre en tu teléfono y nunca en internet. Depende de que tu teléfono lo sepa hacer sin conexión."),
                Cambio(TipoCambio.NUEVO, "Compartir a wtfuck desde otras apps, tus chats recientes en el menú de compartir y un widget con los mensajes sin leer."),
                Cambio(TipoCambio.NUEVO, "Proxy SOCKS5 o HTTP para las redes que bloquean la app, en Privacidad."),
                Cambio(TipoCambio.NUEVO, "@todos en los grupos, para quien puede fijar mensajes. Una mención te avisa aunque el grupo esté silenciado."),
                Cambio(TipoCambio.NUEVO, "Seleccionar varios mensajes a la vez: mantén pulsado uno y toca los demás para copiarlos, reenviarlos, destacarlos o borrarlos juntos."),
                Cambio(TipoCambio.NUEVO, "Mensajes destacados con una estrella: los de un chat en su menú, y los de todos en el menú de la lista."),
                Cambio(TipoCambio.NUEVO, "Responder en privado a un mensaje de un grupo: se abre tu chat con esa persona, con el mensaje citado."),
                Cambio(TipoCambio.NUEVO, "Varias fotos y videos de una vez, hasta 10, con un solo pie."),
                Cambio(TipoCambio.NUEVO, "Fotos y videos como spoiler: llegan difuminados hasta que los tocan."),
                Cambio(TipoCambio.NUEVO, "Recordarme este mensaje: eliges cuándo y, a esa hora, una notificación te lleva a él."),
                Cambio(TipoCambio.NUEVO, "Un sonido y un fondo propios para cada chat, en el menú del chat. Viven solo en tu teléfono."),
                Cambio(TipoCambio.NUEVO, "Copia de seguridad automática: cada día o cada semana, cifrada con tu frase, en la carpeta que elijas. Se guardan las dos últimas."),
                Cambio(TipoCambio.NUEVO, "Tu enlace y QR para que te escriban sin buscarte, en Perfil. Lo cambias o lo apagas cuando quieras, y el de otros se escanea desde Nuevo."),
                Cambio(TipoCambio.NUEVO, "Listas de difusión: un mensaje a varias personas, cada una en su chat contigo y sin ver a quién más le llegó. En el menú de la lista de chats."),
                Cambio(TipoCambio.MEJORA, "Modo cerca: ahora sí manda mensajes sin internet a quien tengas al lado, por Bluetooth (antes solo recibía). Empareja los teléfonos una vez; sigue funcionando con la pantalla apagada y te dice cuáles llegaron así."),
                Cambio(TipoCambio.MEJORA, "Las fotos del chat pasan por el editor: recorte, giro, filtros, textos y stickers. Si no tocas nada, sale la original."),
                Cambio(TipoCambio.MEJORA, "Lo que dejas escrito sin enviar se guarda por chat, y la lista te lo recuerda."),
                Cambio(TipoCambio.MEJORA, "Teclado incógnito, encendido: le pide al teclado que no aprenda lo que escribes."),
                Cambio(TipoCambio.MEJORA, "Las notas de voz seguidas se escuchan una tras otra, sin tocar cada una."),
                Cambio(TipoCambio.MEJORA, "Ver una vez: quien la mandó ve \"abierta\" cuando la abres, si los dos tienen activadas las confirmaciones de lectura. Y en tus otros aparatos también se da por vista."),
                Cambio(TipoCambio.MEJORA, "Los mensajes que no logran salir se pueden ver, y descartar, tocando la barra \"Por enviar\"."),
                Cambio(TipoCambio.SEGURIDAD, "Antes de abrir un enlace de un mensaje, la app pregunta y te dice a qué sitio lleva de verdad, con un aviso si intenta disfrazarse."),
                Cambio(TipoCambio.ARREGLO, "Tocar una notificación abre el chat, y no la lista."),
                Cambio(TipoCambio.ARREGLO, "Los borradores se perdían cada vez que abrías la app. Ya no."),
                Cambio(TipoCambio.ARREGLO, "Mantener pulsado un enlace o una foto abre el menú del mensaje, en vez de abrir el enlace o la foto."),
                Cambio(TipoCambio.ARREGLO, "Lo que escribes en otro de tus aparatos se ve como tuyo, y ya no te llega como una notificación."),
                Cambio(TipoCambio.ARREGLO, "Ya no aparece un aviso de \"fallo\" cuando el teléfono cierra wtfuck en segundo plano para liberar memoria, como hacen Honor y Huawei. No era un fallo."),
                Cambio(TipoCambio.ARREGLO, "Los chats archivados se abrían vacíos. Ya no."),
                Cambio(TipoCambio.ARREGLO, "Si mandabas muchos mensajes muy rápido, algunos quedaban como fallidos. Ahora esperan un momento y salen solos."),
            ),
        ),
        NotasVersion(
            version = "0.6.2",
            fecha = "04/10/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Nueva pestaña Social, en lugar de Contactos: ahí están los estados y el directorio de Usuarios. Los estados ya no ocupan la parte de arriba de tus chats."),
                Cambio(TipoCambio.NUEVO, "Editor de estados: fotos siempre en vertical y con buena resolución, que puedes encuadrar, girar y decorar con filtros, textos y stickers. También estados de texto, de video y de audio grabado al momento."),
                Cambio(TipoCambio.NUEVO, "Usuarios: un directorio para que te encuentre gente que no sabe tu usuario. Es opcional y viene apagado; si quieres aparecer, actívalo en Privacidad."),
                Cambio(TipoCambio.MEJORA, "Contactos ahora está en el botón Nuevo, y se busca por @usuario en vez de por teléfono."),
                Cambio(TipoCambio.NUEVO, "Puedes borrar tu cuenta desde Privacidad, abajo de todo. Pide confirmar varias veces, y tienes 30 días para arrepentirte."),
                Cambio(TipoCambio.ARREGLO, "Las notificaciones llegan con la app en segundo plano o cerrada. Antes el mensaje se recibía, pero el aviso se perdía."),
                // SEGURIDAD y no ARREGLO, por lo mismo que los temporales de la
                // 0.6.0: quien recibio ese "leido" falso saco conclusiones de
                // algo que no paso, y conviene que lo sepa.
                Cambio(TipoCambio.SEGURIDAD, "Si dejabas un chat abierto y salías de la app, a la otra persona le llegaba \"leído\" aunque no lo hubieras visto, y a ti no te avisaba. Ya no pasa."),
                Cambio(TipoCambio.ARREGLO, "Al abrir un chat ves el último mensaje, y el teclado ya no tapa lo nuevo."),
                Cambio(TipoCambio.ARREGLO, "Las respuestas ya no aparecen escondidas entre mensajes viejos cuando el teléfono de la otra persona tiene mal la hora."),
                Cambio(TipoCambio.MEJORA, "En Ajustes > Notificaciones, la sección \"Con la app cerrada\" te dice qué falta para que lleguen los avisos, con los pasos para Honor, Huawei, Xiaomi y otras marcas."),
                Cambio(TipoCambio.ARREGLO, "Si con una persona todavía no se puede cifrar, tus mensajes a los demás salen igual. Antes se quedaban todos en \"Enviando...\"."),
                Cambio(TipoCambio.ARREGLO, "Añadir a alguien a una llamada ahora sí arranca la llamada del grupo, y a la otra persona le suena."),
            ),
        ),
        NotasVersion(
            version = "0.6.1",
            fecha = "29/09/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "En una llamada de dos ya puedes anadir a otra persona: se crea un grupo con los tres y la llamada sigue ahi. El grupo se queda en tus chats."),
                Cambio(TipoCambio.MEJORA, "En la llamada se ve la foto de la persona, no sus iniciales."),
                // ARREGLO y no MEJORA: para quien lo sufrio, esto no era una
                // funcion que faltaba, era la app cerrandose en la cara.
                Cambio(TipoCambio.ARREGLO, "Las llamadas ya no cierran la app. Pasaba solo en la version publicada -no en desarrollo- y por eso tardo en verse: el optimizador borraba unas clases que WebRTC busca al arrancar la llamada."),
                Cambio(TipoCambio.NUEVO, "Boton \"Buscar actualizacion\" al final del perfil, para comprobar cuando quieras si hay una version nueva. Tambien te dice cuando ya tienes la ultima."),
                Cambio(TipoCambio.MEJORA, "Si la app se cierra de golpe -sin llegar a avisar-, ahora recupera del sistema el motivo y te lo ofrece al volver a abrirla. Antes esos cierres no dejaban ningun rastro."),
            ),
        ),
        NotasVersion(
            version = "0.6.0",
            fecha = "27/09/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Copia de seguridad cifrada: guarda tus chats con sus fotos en un archivo con una frase, y recupéralos si cambias o pierdes el teléfono."),
                Cambio(TipoCambio.MEJORA, "La app te recuerda cuándo hiciste la última copia de seguridad, para que no se te pase."),
                // Se declara como SEGURIDAD y no como ARREGLO a proposito:
                // quien uso los mensajes temporales antes de esta version creyo
                // que se borraban en los dos telefonos y solo se borraban en el
                // suyo. Eso no es un detalle que se arregla, es algo que la
                // persona necesita saber para decidir si tiene que borrar una
                // conversacion a mano.
                Cambio(TipoCambio.SEGURIDAD, "Los mensajes temporales ahora se borran de verdad en los DOS teléfonos. Antes desaparecían solo del tuyo y se quedaban en el de la otra persona. Si usaste esta función antes de esta versión, esos mensajes siguen en el otro teléfono."),
                Cambio(TipoCambio.NUEVO, "Mensajes temporales en chats de dos: antes solo se podían activar en grupos, y solo por un administrador."),
                Cambio(TipoCambio.MEJORA, "El temporizador ahora se ve: sale junto al nombre en el chat, dice en cuánto está, y queda escrito en la conversación cuando alguien lo cambia."),
                Cambio(TipoCambio.SEGURIDAD, "Recuperar la cuenta por SMS ahora pide tambien el codigo de dos pasos. Antes el SMS lo saltaba: quien se quedara con tu numero podia cambiarte la contrasena y cerrarte todas las sesiones con el segundo factor puesto."),
                Cambio(TipoCambio.ARREGLO, "La app ya no puede reenviar el mismo mensaje dos veces al reconectarse."),
                Cambio(TipoCambio.MEJORA, "La lista de chats va mas suelta con historiales grandes."),
                Cambio(TipoCambio.NUEVO, "Codigo de recuperacion: si pierdes el telefono, es lo unico que te devuelve la cuenta. Creado en Cuenta, se anota en papel. Antes, perder el telefono era perder la cuenta para siempre."),
                Cambio(TipoCambio.NUEVO, "La copia de seguridad puede llevar tu identidad cifrada. Al restaurarla en otro telefono conservas tu numero de seguridad y a tus contactos no les salta ninguna alarma."),
                Cambio(TipoCambio.ARREGLO, "La pantalla de copia de seguridad decia que para restaurar en un telefono nuevo habia que entrar primero a la cuenta, y en un telefono nuevo no se podia entrar. Ahora dice lo que hace falta de verdad."),
                Cambio(TipoCambio.MEJORA, "Si la app se cierra sola, guarda un informe en tu telefono y te ofrece enviarlo. No lleva el texto de tus chats ni tu usuario, y puedes leerlo entero antes de decidir."),
                Cambio(TipoCambio.ARREGLO, "Los mensajes escritos sin conexion ahora salen solos cuando vuelve la red, aunque hayas cerrado la app. Antes se quedaban esperando a que la volvieras a abrir."),
                Cambio(TipoCambio.SEGURIDAD, "El codigo de recuperacion detecta mejor las erratas: antes casi la mitad de los errores en el ultimo caracter se aceptaban en silencio."),
                Cambio(TipoCambio.NUEVO, "Nuevo ajuste para bloquear capturas de pantalla dentro de la app. Apagado por defecto: hay motivos legitimos para capturar una conversacion propia."),
                Cambio(TipoCambio.ARREGLO, "En Android anterior al 13, la pantalla decia que con el bloqueo activo la app salia en blanco en recientes, y no era cierto. Ahora lo dice claro y ofrece como taparla."),
                Cambio(TipoCambio.MEJORA, "Si un video o un archivo no cabe, se avisa ANTES de enviarlo y con los dos numeros -lo que pesa y el limite-, en vez de dejar un mensaje en rojo."),
                Cambio(TipoCambio.NUEVO, "Exportar una conversacion a un archivo de texto, desde el menu del chat. Los mensajes temporales NO se exportan: quien los escribio pidio que no quedaran guardados."),
                Cambio(TipoCambio.NUEVO, "Buscar en TODOS los chats a la vez desde el buscador de la lista: ya no hace falta acordarse de en que conversacion se dijo algo."),
                Cambio(TipoCambio.NUEVO, "Puedes elegir el color de la app: seis acentos en Perfil > Apariencia. El ambar de \"pendiente\" y el coral de \"error\" no cambian, porque son significado y no decoracion."),
                Cambio(TipoCambio.NUEVO, "Fondo para el chat: degradado, con tu color, o mas oscuro. Las burbujas siguen opacas, asi que el texto se lee igual de bien."),
                Cambio(TipoCambio.MEJORA, "Las burbujas tienen pico y los mensajes seguidos de la misma persona se agrupan, en vez de verse como fichas sueltas."),
            ),
        ),
        NotasVersion(
            version = "0.5.1",
            fecha = "27/09/2026",
            cambios = listOf(
                Cambio(TipoCambio.MEJORA, "Al desbloquear el teléfono, la app ya no muestra por un momento un aviso de \"sin conexión\" que desaparece solo."),
            ),
        ),
        NotasVersion(
            version = "0.5.0",
            fecha = "27/09/2026",
            cambios = listOf(
                Cambio(TipoCambio.MEJORA, "Para administradores: la lista de personas del panel muestra los últimos registros al abrirla, sin tener que buscar."),
            ),
        ),
        NotasVersion(
            version = "0.4.0",
            fecha = "27/09/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Esta sección de Novedades: aquí ves qué cambió en cada versión."),
            ),
        ),
        NotasVersion(
            version = "0.3.0",
            fecha = "27/09/2026",
            cambios = listOf(
                Cambio(TipoCambio.MEJORA, "La app pesa mucho menos: la descarga pasó de 162 MB a 26 MB."),
                Cambio(TipoCambio.NUEVO, "La app te avisa sola cuando hay una versión nueva y la instalas con un toque, sin ir al navegador."),
                Cambio(TipoCambio.SEGURIDAD, "Las actualizaciones solo se descargan por conexión segura y se verifican antes de instalar."),
                Cambio(TipoCambio.MEJORA, "Puedes ver qué versión tienes al final de tu perfil."),
            ),
        ),
        NotasVersion(
            version = "0.2.0",
            fecha = "26/09/2026",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Registro por invitación: en servidores cerrados entras con un código que te comparte alguien de dentro."),
                Cambio(TipoCambio.NUEVO, "Al terminar una llamada, en el chat queda cuánto duró."),
                Cambio(TipoCambio.MEJORA, "Tu foto de perfil y de portada se ajustan solas al subirlas; tócalas para verlas a pantalla completa."),
            ),
        ),
        NotasVersion(
            version = "0.1.0",
            fecha = "Primera versión",
            cambios = listOf(
                Cambio(TipoCambio.NUEVO, "Mensajería cifrada de extremo a extremo, sin número de teléfono: solo tu usuario."),
            ),
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovedadesPantalla(onAtras: () -> Unit) {
    Scaffold(
        containerColor = BgBase,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgSurface),
                navigationIcon = {
                    IconButton(onClick = onAtras) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atras", tint = TextoPrimario)
                    }
                },
                title = { Text("Novedades", color = TextoPrimario, maxLines = 1) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(14.dp, 14.dp, 14.dp, 28.dp),
        ) {
            items(Novedades.historial, key = { it.version }) { v ->
                TarjetaVersion(v, esActual = v.version == BuildConfig.VERSION_NAME)
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun TarjetaVersion(v: NotasVersion, esActual: Boolean) {
    Surface(color = BgSurface, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Versión ${v.version}", color = TextoPrimario,
                     fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                // "La que tienes": ubica a la persona sin que tenga que ir a
                // mirar el numero al perfil y volver a comparar.
                if (esActual) {
                    Spacer(Modifier.width(8.dp))
                    Surface(color = Cian.copy(alpha = 0.15f), shape = RoundedCornerShape(6.dp)) {
                        Text("La que tienes", color = Cian, fontSize = 11.sp,
                             modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(v.fecha, color = TextoTerciario, fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
            v.cambios.forEach { c ->
                FilaCambio(c)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun FilaCambio(c: Cambio) {
    Row(verticalAlignment = Alignment.Top) {
        // La etiqueta de tipo, de ancho fijo, para que los textos de la derecha
        // arranquen todos a la misma altura y la columna se lea de corrido.
        Surface(
            color = colorDe(c.tipo).copy(alpha = 0.15f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.width(84.dp),
        ) {
            Text(
                c.tipo.etiqueta,
                color = colorDe(c.tipo),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            c.texto,
            color = TextoSecundario,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}
