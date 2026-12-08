package com.wtfuck.app.datos

/**
 * "Silenciar llamadas de desconocidos": cuando una llamada entrante no suena.
 *
 * ## Que es un desconocido
 *
 * Alguien que **no esta en mis contactos** y **a quien nunca le escribi** en un
 * chat directo. Las dos cosas a la vez: alguien con quien ya converso pero no
 * agende no es un desconocido para mi, y alguien agendado tampoco, aunque
 * nunca le haya escrito.
 *
 * ## Que pasa con la llamada
 *
 * No suena ni se abre la pantalla de llamada: se avisa con una notificacion
 * sin sonido. Del otro lado la llamada sigue sonando hasta que se corta sola,
 * como si no la hubiera visto, y en mi historial queda como perdida. No se
 * rechaza: rechazar le diria a quien llama que estoy aqui y que no quise.
 *
 * ## Por que solo en llamadas directas
 *
 * A un grupo se entra por decision propia, y la llamada del grupo es del
 * grupo. Silenciar a un miembro que no tengo agendado dejaria a la persona
 * afuera de las llamadas de su propio grupo sin entender por que.
 *
 * Es un ajuste de ESTE telefono: cada aparato decide si suena. No viaja al
 * servidor, que ni siquiera sabe si la llamada sono.
 */
object LlamadasDesconocidas {

    fun silenciar(
        ajusteActivo: Boolean,
        esDirecta: Boolean,
        esContacto: Boolean,
        leEscribiAlgunaVez: Boolean,
    ): Boolean = ajusteActivo && esDirecta && !esContacto && !leEscribiAlgunaVez
}
