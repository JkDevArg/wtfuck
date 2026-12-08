package com.wtfuck.app.datos

/**
 * Hilos de respuestas: todas las respuestas a un mensaje, juntas.
 *
 * ## De donde sale
 *
 * No hay nada nuevo en el sobre. Cada respuesta ya trae `respondeA`, el id del
 * mensaje que cita, y eso alcanza para armar el arbol en este telefono. Por eso
 * funciona con mensajes viejos, con la web y con cualquier version de la app:
 * nadie tiene que mandar nada distinto.
 *
 * ## Que cuenta como "del hilo"
 *
 * Las respuestas a un mensaje **y las respuestas a esas respuestas**, hasta el
 * fondo. Una conversacion que se ramifica sigue siendo sobre lo mismo, y
 * cortar en el primer nivel dejaria afuera justo la parte en la que se
 * contestaron entre ellos.
 *
 * No cuentan los mensajes de sistema ni los retirados: un "mensaje eliminado"
 * en el contador seria una respuesta que no se puede leer.
 *
 * ## Ciclos
 *
 * Un cliente modificado puede mandar un mensaje que se responde a si mismo, o
 * dos que se responden entre ellos (los ids los elige quien envia). Con un
 * recorrido ingenuo eso es un bucle infinito en el hilo principal: la pantalla
 * se congela al abrir el chat. Por eso se recorre con un conjunto de visitados.
 */
class Hilos private constructor(private val hijos: Map<String, List<MensajeEnt>>) {

    private val cuentas = HashMap<String, Int>()

    /** Cuantas respuestas cuelgan de [id], contando las respuestas a respuestas. */
    fun cuantas(id: String): Int = cuentas.getOrPut(id) { de(id).size }

    /** Las respuestas a [id] y a sus respuestas, en orden cronologico. Sin [id]. */
    fun de(id: String): List<MensajeEnt> {
        if (hijos[id].isNullOrEmpty()) return emptyList()
        val vistos = hashSetOf(id)
        val salida = ArrayList<MensajeEnt>()
        val pendientes = ArrayDeque<String>().apply { add(id) }
        while (pendientes.isNotEmpty()) {
            for (h in hijos[pendientes.removeFirst()].orEmpty()) {
                if (vistos.add(h.id)) {
                    salida += h
                    pendientes += h.id
                }
            }
        }
        return salida.sortedWith(compareBy({ it.creadoEn }, { it.id }))
    }

    companion object {
        val VACIO = Hilos(emptyMap())

        fun de(mensajes: List<MensajeEnt>): Hilos = Hilos(
            mensajes
                .filter { !it.esSistema && !it.retirado && !it.respondeA.isNullOrBlank() }
                .groupBy { it.respondeA!! },
        )
    }
}
