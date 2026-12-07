/*
 * Filename: Section.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

/** The screens of the app that need a workspace. */
enum class Section(val label: String) {
    HOJE("Hoje"),
    PLANO("Plano"),
    TAREFAS("Tarefas"),
    ESTUDAR("Estudar"),
    PRATICAR("Praticar"),
    CADERNO("Caderno"),
    BIBLIOTECA("Biblioteca"),
    ACERVO("Acervo"),
    GERAR("Gerar"),
    REVISAO("Revisão"),
    ITENS("Itens"),
    CHAT("Chat"),
    TEMPO("Tempo"),
    ESTATISTICAS("Estatísticas"),
    CONFIGURACOES("Configurações"),
    DISPOSITIVOS("Dispositivos"),
}
