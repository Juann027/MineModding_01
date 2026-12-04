package com.respectcraft.scaling;

/**
 * Quando uma propriedade escalada e calculada (Etapa 4.16.2). So descreve a intencao; quem respeita e o sistema que
 * le o valor:
 * <ul>
 *   <li>{@link #ON_ACTIVATION}: calculada uma vez quando a habilidade/finalizacao comeca (snapshot em
 *       {@link ScalingSnapshot}); mudar atributos no meio da conjuracao/cena nao muda o valor. Padrao de ativas e
 *       finalizacoes ({@code ActiveSkillService}, {@code FinisherTestMechanic}).</li>
 *   <li>{@link #DYNAMIC}: lida no momento do uso (passivas, modificadores de atributo), sempre pelo
 *       {@link ScalingCache}: so recalcula quando a ficha (atributos) ou as condicoes mudam, nunca por tick.</li>
 * </ul>
 */
public enum EvaluationPolicy { ON_ACTIVATION, DYNAMIC }
