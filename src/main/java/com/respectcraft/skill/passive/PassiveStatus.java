package com.respectcraft.skill.passive;

import com.respectcraft.status.StatusEntry;
import java.util.List;
import net.minecraft.network.chat.Component;

/**
 * Como uma passiva aparece no painel Body & Status (Etapa 4.16.1). Recebe a intensidade <b>efetiva</b> (a mesma que
 * {@link PassiveService} entrega ao gancho de dano, ja combinada por {@link PassiveRules#activePassives}) e escreve as
 * linhas mecanicas (resistencia, imunidade, absorcao, modificador de combate). Use as mesmas funcoes de regra que o
 * gancho usa (ex.: {@link PassiveRules#resistanceReduction}); nunca uma conta so para a interface.
 */
@FunctionalInterface
public interface PassiveStatus {
    /**
     * @param def    a passiva
     * @param amount intensidade efetiva
     * @param source de onde vem (Element, espaco e habilidade) para a linha
     * @param out    linhas a acrescentar
     */
    void describe(PassiveDef def, double amount, Component source, List<StatusEntry> out);
}
