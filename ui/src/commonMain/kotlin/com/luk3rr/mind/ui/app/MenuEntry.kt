/*
 * Filename: MenuEntry.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

/** A screen as a tab of its menu entry. */
data class MenuTab(val section: Section, val label: String)

private infix fun Section.named(label: String) = MenuTab(this, label)

/**
 * The entries of the menu, in the order they are shown. Screens that are steps of the same task share an entry, as its
 * tabs; the first one is where the entry leads.
 */
enum class MenuEntry(val label: String, vararg tabs: MenuTab) {
    HOJE("Hoje", Section.HOJE named "Hoje"),
    PLANO("Plano", Section.PLANO named "Ciclo", Section.TAREFAS named "Tarefas"),
    BIBLIOTECA(
        "Biblioteca",
        Section.BIBLIOTECA named "Materiais",
        Section.ACERVO named "Acervo",
        Section.ITENS named "Itens",
    ),
    GERAR("Gerar", Section.GERAR named "Gerar", Section.REVISAO named "Revisão"),
    ESTUDAR(
        "Estudar",
        Section.ESTUDAR named "Cards",
        Section.PRATICAR named "Questões",
        Section.CADERNO named "Caderno de erros",
    ),
    ESTATISTICAS("Estatísticas", Section.ESTATISTICAS named "Desempenho", Section.TEMPO named "Tempo"),
    CHAT("Chat", Section.CHAT named "Chat"),
    CONFIGURACOES(
        "Configurações",
        Section.CONFIGURACOES named "Geral",
        Section.DISPOSITIVOS named "Dispositivos",
    ),
    ;

    val tabs: List<MenuTab> = tabs.toList()

    companion object {
        fun of(section: Section): MenuEntry = entries.first { entry -> entry.tabs.any { it.section == section } }
    }
}

/** The entries of the menu that have a section in [sections]. */
internal fun menuOf(sections: List<Section>): List<MenuEntry> =
    MenuEntry.entries.filter { entry -> entry.tabs.any { it.section in sections } }

/** The [sections] in the order the menu shows them. */
internal fun inMenuOrder(sections: List<Section>): List<Section> =
    MenuEntry.entries.flatMap { entry -> entry.tabs.map { it.section } }.filter { it in sections }

/** Where a screen is, as "Estudar › Questões"; just the name for an entry that is a single screen. */
internal fun pathOf(section: Section): String {
    val entry = MenuEntry.of(section)
    if (entry.tabs.size == 1) return entry.label
    return "${entry.label} › ${entry.tabs.first { it.section == section }.label}"
}
