package com.respectcraft.relic.synergy;

/**
 * Cache por jogador (Etapa 4.18.4), guardado no estado TRANSITORIO do jogador (some no logout e na morte; nada e
 * salvo). Se a versao do catalogo e o snapshot (equipamento + ficha + Element) nao mudaram e a ultima avaliacao nao
 * consultou o mundo, devolve o resultado anterior sem avaliar nada. Com condicoes externas ativas, reavalia (o chamador
 * so chama no ritmo limitado do servidor) e o adaptador compara o resultado com o anterior antes de recolocar
 * modificadores.
 */
public final class SynergyCache {
    private long version = Long.MIN_VALUE;
    private SynergySnapshot snapshot;
    private SynergyResult result = SynergyResult.NONE;
    private long evaluations, hits;

    public synchronized SynergyResult get(SynergyCatalog catalog, SynergySnapshot s, SynergyCondition.Externals externals) {
        if (catalog.version() == version && s.equals(snapshot) && !result.dynamic()) {
            hits++;
            return result;
        }
        result = SynergyEngine.evaluate(catalog, s, externals);
        version = catalog.version();
        snapshot = s;
        evaluations++;
        return result;
    }

    /** Ultimo resultado (sem avaliar). */
    public synchronized SynergyResult last() { return result; }

    public synchronized void invalidate() {
        version = Long.MIN_VALUE;
        snapshot = null;
    }

    public synchronized long evaluations() { return evaluations; }
    public synchronized long hits() { return hits; }
}
