import java.util.*;
import java.util.stream.*;
import java.util.random.RandomGenerator;

/**
 * SIMULADOR DE PLANIFICACIÓN DE PROCESOS - ALGORITMO SJF (Non-preemptive)
 * 
 * Implementación funcional pura del algoritmo Shortest Job First sin apropiación.
 * Incluye: generación de procesos, planificación, métricas y reportes.
 */

public class SimuladorSJF {

    // ============================================================================
    // FASE 0: DEFINICIONES DE DATOS (Registros Inmutables)
    // ============================================================================
    
    /**
     * Representa un proceso con sus parámetros iniciales.
     * Es un Record inmutable para garantizar pureza funcional.
     */
    record Proceso(
        int id,
        int tiempoArribo,
        int tiempoRafaga
    ) {}
    
    /**
     * Representa un proceso con sus métricas calculadas después de planificación.
     */
    record ProcesoPlanificado(
        int id,
        int tiempoArribo,
        int tiempoRafaga,
        int tiempoInicio,
        int tiempoFinalizacion,
        int tiempoRetorno,       // Tiempo de finalización - Tiempo de arribo
        int tiempoEspera          // Tiempo de retorno - Tiempo de ráfaga
    ) {}
    
    /**
     * Agrupa las métricas promedio de una corrida.
     */
    record MetricasCorreda(
        int numeroCorreda,
        double tiempoEsperaPromedio,
        double tiempoRetornoPromedio,
        List<ProcesoPlanificado> procesosEjecutados
    ) {}
    
    /**
     * Agrupa las métricas finales de todas las corridas.
     */
    record ReporteFinal(
        int totalCorridas,
        double tiempoEsperaPromedioGlobal,
        double tiempoRetornoPromedioGlobal,
        List<MetricasCorreda> corridas
    ) {}

    // ============================================================================
    // FASE 1: GENERACIÓN DE PROCESOS
    // ============================================================================
    
    /**
     * Función pura que genera N procesos aleatorios.
     * 
     * @param cantidadProcesos Número de procesos a generar
     * @param tiempoArribo Tiempo de arribo (fijo para simplificar)
     * @param burstTimeMin Mínimo de tiempo de ráfaga
     * @param burstTimeMax Máximo de tiempo de ráfaga
     * @return Lista inmutable de procesos generados
     */
    static List<Proceso> generarProcesos(int cantidadProcesos, int tiempoArribo, 
                                         int burstTimeMin, int burstTimeMax) {
        RandomGenerator random = RandomGenerator.getDefault();
        
        return IntStream.range(0, cantidadProcesos)
            .mapToObj(id -> new Proceso(
                id + 1,  // IDs comienzan en 1
                tiempoArribo,
                random.nextInt(burstTimeMin, burstTimeMax + 1)
            ))
            .toList();  // Retorna lista inmutable
    }

    // ============================================================================
    // FASE 2: PLANIFICACIÓN CON ALGORITMO SJF (Non-preemptive)
    // ============================================================================
    
    /**
     * Ordena los procesos por tiempoRafaga (ascendente) manteniendo el orden FIFO
     * para procesos con igual tiempoRafaga.
     * 
     * @param procesos Lista de procesos a planificar
     * @return Lista de procesos planificados con métricas calculadas
     */
    static List<ProcesoPlanificado> planificarSJF(List<Proceso> procesos) {
        // Función que calcula las métricas de ejecución
        var procesosOrdenados = procesos.stream()
            .sorted(Comparator.comparingInt(Proceso::tiempoRafaga)
                             .thenComparingInt(Proceso::tiempoArribo))
            .toList();
        
        // Función auxiliar que calcula métricas acumulativas
        var procesosConMetricas = procesosOrdenados.stream()
            .reduce(
                new ArrayList<ProcesoPlanificado>(),  // Acumulador inicial (vacío)
                (acumulador, proceso) -> {
                    // Calcular tiempo de inicio (cuando el CPU está libre)
                    int tiempoInicio = acumulador.isEmpty()
                        ? Math.max(proceso.tiempoArribo, 0)
                        : Math.max(acumulador.get(acumulador.size() - 1).tiempoFinalizacion, 
                                 proceso.tiempoArribo);
                    
                    int tiempoFinalizacion = tiempoInicio + proceso.tiempoRafaga;
                    int tiempoRetorno = tiempoFinalizacion - proceso.tiempoArribo;
                    int tiempoEspera = tiempoRetorno - proceso.tiempoRafaga;
                    
                    // Crear nuevo proceso con métricas
                    ProcesoPlanificado procesoPlanificado = new ProcesoPlanificado(
                        proceso.id,
                        proceso.tiempoArribo,
                        proceso.tiempoRafaga,
                        tiempoInicio,
                        tiempoFinalizacion,
                        tiempoRetorno,
                        tiempoEspera
                    );
                    
                    // Retornar nuevo acumulador con el proceso añadido
                    var nuevoAcumulador = new ArrayList<>(acumulador);
                    nuevoAcumulador.add(procesoPlanificado);
                    return nuevoAcumulador;
                },
                (acc1, acc2) -> {  // Combinador para paralelismo (no usado aquí)
                    acc1.addAll(acc2);
                    return acc1;
                }
            );
        
        return Collections.unmodifiableList(procesosConMetricas);
    }

    // ============================================================================
    // FASE 3: CÁLCULO DE MÉTRICAS POR CORRIDA
    // ============================================================================
    
    /**
     * Función pura que calcula las métricas promedio de una corrida.
     * 
     * @param procesosEjecutados Procesos con sus métricas individuales
     * @param numeroCorreda Identificador de la corrida
     * @return MetricasCorreda con promedios calculados
     */
    static MetricasCorreda calcularMetricasCorreda(List<ProcesoPlanificado> procesosEjecutados, 
                                                   int numeroCorreda) {
        double tiempoEsperaPromedio = procesosEjecutados.stream()
            .mapToInt(ProcesoPlanificado::tiempoEspera)
            .average()
            .orElse(0.0);
        
        double tiempoRetornoPromedio = procesosEjecutados.stream()
            .mapToInt(ProcesoPlanificado::tiempoRetorno)
            .average()
            .orElse(0.0);
        
        return new MetricasCorreda(
            numeroCorreda,
            tiempoEsperaPromedio,
            tiempoRetornoPromedio,
            Collections.unmodifiableList(procesosEjecutados)
        );
    }

    // ============================================================================
    // FASE 3: EJECUCIÓN DE MÚLTIPLES CORRIDAS
    // ============================================================================
    
    /**
     * Función pura que ejecuta el simulador X cantidad de veces.
     * Cada corrida genera nuevos procesos aleatorios, los planifica y calcula métricas.
     * 
     * @param cantidadCorridas Número de veces a ejecutar el simulador
     * @param cantidadProcesos Cantidad de procesos por corrida
     * @param burstTimeMin Mínimo de tiempo de ráfaga
     * @param burstTimeMax Máximo de tiempo de ráfaga
     * @return Lista de métricas de cada corrida
     */
    static List<MetricasCorreda> ejecutarMultiplesCorridas(int cantidadCorridas, 
                                                           int cantidadProcesos,
                                                           int burstTimeMin,
                                                           int burstTimeMax) {
        return IntStream.rangeClosed(1, cantidadCorridas)
            .mapToObj(numeroCorreda -> {
                // Generar procesos para esta corrida
                List<Proceso> procesos = generarProcesos(
                    cantidadProcesos, 0, burstTimeMin, burstTimeMax
                );
                
                // Planificar con SJF
                List<ProcesoPlanificado> procesosPlanificados = planificarSJF(procesos);
                
                // Calcular métricas de la corrida
                return calcularMetricasCorreda(procesosPlanificados, numeroCorreda);
            })
            .toList();
    }

    // ============================================================================
    // FASE 4: GENERACIÓN DE REPORTES
    // ============================================================================
    
    /**
     * Función pura que genera el reporte final agregando todas las corridas.
     * 
     * @param corridas Lista de métricas de cada corrida
     * @return ReporteFinal con métricas globales
     */
    static ReporteFinal generarReporte(List<MetricasCorreda> corridas) {
        double tiempoEsperaPromedioGlobal = corridas.stream()
            .mapToDouble(MetricasCorreda::tiempoEsperaPromedio)
            .average()
            .orElse(0.0);
        
        double tiempoRetornoPromedioGlobal = corridas.stream()
            .mapToDouble(MetricasCorreda::tiempoRetornoPromedio)
            .average()
            .orElse(0.0);
        
        return new ReporteFinal(
            corridas.size(),
            tiempoEsperaPromedioGlobal,
            tiempoRetornoPromedioGlobal,
            Collections.unmodifiableList(corridas)
        );
    }

    // ============================================================================
    // FUNCIONES DE SALIDA / PRESENTACIÓN
    // ============================================================================
    
    /**
     * Imprime una corrida individual con sus procesos y métricas.
     */
    static void imprimirCorreda(MetricasCorreda metricas) {
        System.out.println("\n" + "=".repeat(100));
        System.out.printf("CORRIDA #%d | Procesos: %d%n", metricas.numeroCorreda, 
                         metricas.procesosEjecutados.size());
        System.out.println("=".repeat(100));
        System.out.printf("%-8s %-12s %-15s %-15s %-15s %-15s %-15s%n",
            "ID", "Arribo", "Ráfaga", "Inicio", "Fin", "Retorno", "Espera");
        System.out.println("-".repeat(100));
        
        metricas.procesosEjecutados.forEach(p ->
            System.out.printf("%-8d %-12d %-15d %-15d %-15d %-15d %-15d%n",
                p.id, p.tiempoArribo, p.tiempoRafaga, p.tiempoInicio, 
                p.tiempoFinalizacion, p.tiempoRetorno, p.tiempoEspera)
        );
        
        System.out.println("-".repeat(100));
        System.out.printf("PROMEDIO DE ESPERA: %.2f | PROMEDIO DE RETORNO: %.2f%n",
            metricas.tiempoEsperaPromedio, metricas.tiempoRetornoPromedio);
    }
    
    /**
     * Imprime el reporte final con métricas agregadas de todas las corridas.
     */
    static void imprimirReporteFinal(ReporteFinal reporte) {
        System.out.println("\n\n" + "█".repeat(100));
        System.out.println("█" + " ".repeat(98) + "█");
        System.out.printf("█  REPORTE FINAL - %d CORRIDAS EJECUTADAS%s█%n", 
            reporte.totalCorridas, " ".repeat(56 - String.valueOf(reporte.totalCorridas).length()));
        System.out.println("█" + " ".repeat(98) + "█");
        System.out.println("█".repeat(100));
        
        // Imprimir cada corrida
        reporte.corridas.forEach(SimuladorSJF::imprimirCorreda);
        
        // Imprimir resumen global
        System.out.println("\n" + "█".repeat(100));
        System.out.println("█  MÉTRICAS GLOBALES (Promedio de todas las corridas):");
        System.out.println("█".repeat(100));
        System.out.printf("█  Tiempo de Espera Promedio Global:    %.2f%s█%n",
            reporte.tiempoEsperaPromedioGlobal, " ".repeat(59 - String.format("%.2f", reporte.tiempoEsperaPromedioGlobal).length()));
        System.out.printf("█  Tiempo de Retorno Promedio Global:   %.2f%s█%n",
            reporte.tiempoRetornoPromedioGlobal, " ".repeat(59 - String.format("%.2f", reporte.tiempoRetornoPromedioGlobal).length()));
        System.out.println("█".repeat(100));
    }

    // ============================================================================
    // MAIN: COMPOSICIÓN DE TODAS LAS FASES
    // ============================================================================
    
    public static void main(String[] args) {
        System.out.println("╔════════════════════════════════════════════════════════════════╗");
        System.out.println("║     SIMULADOR DE PLANIFICACIÓN SJF (Non-preemptive)            ║");
        System.out.println("╚════════════════════════════════════════════════════════════════╝");
        
        // Parámetros de configuración
        int cantidadCorridas = 5;      // Número de corridas
        int cantidadProcesos = 8;      // Procesos por corrida
        int burstTimeMin = 1;          // Tiempo de ráfaga mínimo
        int burstTimeMax = 20;         // Tiempo de ráfaga máximo
        
        System.out.printf("\n📋 Configuración:%n");
        System.out.printf("   • Corridas: %d%n", cantidadCorridas);
        System.out.printf("   • Procesos por corrida: %d%n", cantidadProcesos);
        System.out.printf("   • Rango de Burst Time: [%d, %d]%n%n", burstTimeMin, burstTimeMax);
        
        // COMPOSICIÓN FUNCIONAL: Ejecutar -> Reportar -> Imprimir
        ReporteFinal reporte = generarReporte(
            ejecutarMultiplesCorridas(cantidadCorridas, cantidadProcesos, 
                                     burstTimeMin, burstTimeMax)
        );
        
        imprimirReporteFinal(reporte);
        
        System.out.println("\n✅ Simulación completada exitosamente.\n");
    }
}
