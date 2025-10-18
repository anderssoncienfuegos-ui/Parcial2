import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;



public class ITCAReservaApp {
    private static final Scanner scanner = new Scanner(System.in);
    private static final AulaRepository aulaRepo = new AulaRepository("aulas.csv");
    private static final ReservaRepository reservaRepo = new ReservaRepository("reservas.csv");

    public static void main(String[] args) {
        // cargar datos
        try {
            aulaRepo.load();
            reservaRepo.load();
        } catch (IOException e) {
            System.out.println("Advertencia: no se encontraron archivos previos o hubo un error al cargar: " + e.getMessage());
        }

        boolean running = true;
        while (running) {
            System.out.println("\n===== GESTOR DE RESERVAS DE AULAS ITCA =====");
            System.out.println("1. Gestion de Aulas");
            System.out.println("2. Registro de Reservas");
            System.out.println("3. Buscar/Modificar/Cancelar Reservas");
            System.out.println("4. Reportes");
            System.out.println("5. Exportar Reportes a TXT");
            System.out.println("6. Guardar y salir");
            System.out.print("Seleccione una opcion: ");
            String opt = scanner.nextLine().trim();
            switch (opt) {
                case "1": manageAulas(); break;
                case "2": registroReservas(); break;
                case "3": gestionarReservas(); break;
                case "4": mostrarReportes(); break;
                case "5": exportarReportes(); break;
                case "6":
                    try {
                        aulaRepo.save();
                        reservaRepo.save();
                        System.out.println("Datos guardados. Saliendo...");
                    } catch (IOException e) {
                        System.out.println("Error al guardar archivos: " + e.getMessage());
                    }
                    running = false; break;
                default: System.out.println("Opcion no valida.");
            }
        }
    }

    // ---------- AULAS ----------
    private static void manageAulas() {
        boolean back = false;
        while (!back) {
            System.out.println("\n--- GESTION DE AULAS ---");
            System.out.println("1. Registrar Aula");
            System.out.println("2. Listar Aulas");
            System.out.println("3. Modificar Aula");
            System.out.println("4. Volver");
            System.out.print("Elija: ");
            String opt = scanner.nextLine().trim();
            try {
                switch (opt) {
                    case "1": registrarAula(); break;
                    case "2": listarAulas(); break;
                    case "3": modificarAula(); break;
                    case "4": back = true; break;
                    default: System.out.println("Opcion no valida.");
                }
            } catch (ValidationException | IOException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    private static void registrarAula() throws ValidationException, IOException {
        System.out.println("-- Registrar Aula --");
        System.out.print("Nombre: "); String nombre = scanner.nextLine().trim();
        System.out.print("Capacidad (numero): "); int cap = readInt();
        System.out.println("Tipo Aula: 1 TEORICA, 2 LABORATORIO, 3 AUDITORIO");
        TipoAula tipo = null;
        switch (readInt()) {
            case 1: tipo = TipoAula.TEORICA; break;
            case 2: tipo = TipoAula.LABORATORIO; break;
            case 3: tipo = TipoAula.AUDITORIO; break;
            default: throw new ValidationException("Tipo de aula invalido.");
        }
        Aula aula = new Aula(aulaRepo.nextId(), nombre, cap, tipo);
        aula.validate();
        aulaRepo.add(aula);
        aulaRepo.save();
        System.out.println("Aula registrada con ID: " + aula.getId());
    }

    private static void listarAulas() {
        System.out.println("-- Listado de Aulas --");
        List<Aula> list = aulaRepo.getAll();
        if (list.isEmpty()) { System.out.println("No hay aulas registradas."); return; }
        System.out.println("Ordenar por: 1 ID, 2 Nombre, 3 Capacidad, 4 Tipo");
        int s = readInt();
        Comparator<Aula> comp;
        switch (s) {
            case 2: comp = Comparator.comparing(Aula::getNombre); break;
            case 3: comp = Comparator.comparingInt(Aula::getCapacidad); break;
            case 4: comp = Comparator.comparing(Aula::getTipo); break;
            default: comp = Comparator.comparingInt(Aula::getId);
        }
        System.out.println("Orden ascendente? s/n");
        String asc = scanner.nextLine().trim();
        if (asc.equalsIgnoreCase("n")) comp = comp.reversed();
        list.stream().sorted(comp).forEach(System.out::println);
    }

    private static void modificarAula() throws ValidationException, IOException {
        System.out.println("-- Modificar Aula --");
        System.out.print("ID Aula: "); int id = readInt();
        Aula a = aulaRepo.findById(id).orElseThrow(() -> new NotFoundException("Aula no encontrada."));
        System.out.println("Aula actual: " + a);
        System.out.print("Nuevo nombre (enter para mantener): "); String nombre = scanner.nextLine().trim();
        if (!nombre.isEmpty()) a.setNombre(nombre);
        System.out.print("Nueva capacidad (0 para mantener): "); int cap = readInt(); if (cap>0) a.setCapacidad(cap);
        System.out.println("Nuevo tipo (0 mantener, 1 TEORICA,2 LAB,3 AUD): "); int t = readInt();
        if (t==1) a.setTipo(TipoAula.TEORICA); else if (t==2) a.setTipo(TipoAula.LABORATORIO); else if (t==3) a.setTipo(TipoAula.AUDITORIO);
        a.validate();
        aulaRepo.update(a);
        aulaRepo.save();
        System.out.println("Aula actualizada.");
    }

    // ---------- RESERVAS ----------
    private static void registroReservas() {
        System.out.println("\n-- Registro de Reservas --");
        System.out.println("1. Reserva Clase\n2. Reserva Evento\n3. Reserva Practica\n4. Volver");
        String opt = scanner.nextLine().trim();
        switch (opt) {
            case "1": altaReserva("CLASE"); break;
            case "2": altaReserva("EVENTO"); break;
            case "3": altaReserva("PRACTICA"); break;
            case "4": return;
            default: System.out.println("Opcion no valida.");
        }
    }

    private static void altaReserva(String tipo) {
        try {
            System.out.println("-- Alta Reserva " + tipo + " --");
            System.out.print("ID Aula: "); int aulaId = readInt();
            Aula aula = aulaRepo.findById(aulaId).orElseThrow(() -> new NotFoundException("Aula no encontrada."));
            System.out.print("Responsable: "); String resp = scanner.nextLine().trim();
            LocalDate fecha = readDate("Fecha (yyyy-MM-dd): ");
            LocalTime inicio = readTime("Hora inicio (HH:mm): ");
            LocalTime fin = readTime("Hora fin (HH:mm): ");
            if (fin.isBefore(inicio) || fin.equals(inicio)) throw new ValidationException("Hora fin debe ser posterior a inicio.");
            Reserva reserva;
            switch (tipo) {
                case "CLASE":
                    System.out.print("Curso o materia: "); String curso = scanner.nextLine().trim();
                    reserva = new ReservaClase(reservaRepo.nextId(), aula, resp, fecha, inicio, fin, curso);
                    break;
                case "EVENTO":
                    System.out.println("Tipo Evento: 1 CONFERENCIA 2 TALLER 3 REUNION");
                    TipoEvento te;
                    switch (readInt()) { case 1: te=TipoEvento.CONFERENCIA; break; case 2: te=TipoEvento.TALLER; break; default: te=TipoEvento.REUNION; }
                    System.out.print("Descripcion breve: "); String desc = scanner.nextLine().trim();
                    reserva = new ReservaEvento(reservaRepo.nextId(), aula, resp, fecha, inicio, fin, te, desc);
                    break;
                default:
                    System.out.print("Practica tipo (descripcion): "); String pract = scanner.nextLine().trim();
                    reserva = new ReservaPractica(reservaRepo.nextId(), aula, resp, fecha, inicio, fin, pract);
            }
            // Validar y checar conflictos
            reserva.validate();
            ensureNoConflict(reserva);
            reservaRepo.add(reserva);
            reservaRepo.save();
            System.out.println("Reserva registrada con ID: " + reserva.getId());
        } catch (ValidationException | NotFoundException | SchedulingConflictException | IOException e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    private static void ensureNoConflict(Reserva nueva) throws SchedulingConflictException {
        List<Reserva> conflicts = reservaRepo.getAll().stream()
                .filter(r -> r.getEstado()==Estado.ACTIVA)
                .filter(r -> r.getAula().getId()==nueva.getAula().getId())
                .filter(r -> r.getFecha().equals(nueva.getFecha()))
                .filter(r -> timesOverlap(r.getInicio(), r.getFin(), nueva.getInicio(), nueva.getFin()))
                .collect(Collectors.toList());
        if (!conflicts.isEmpty()) {
            throw new SchedulingConflictException("Conflicto de horario con la reserva ID: " + conflicts.get(0).getId());
        }
    }

    private static boolean timesOverlap(LocalTime a1, LocalTime b1, LocalTime a2, LocalTime b2) {
        return !a1.isAfter(b2) && !a2.isAfter(b1) && (a1.isBefore(b2) && a2.isBefore(b1));
        // simpler: return a1.isBefore(b2) && a2.isBefore(b1);
    }

    private static void gestionarReservas() {
        System.out.println("\n-- Gestion de Reservas --");
        System.out.println("1. Buscar por ID\n2. Buscar por responsable (texto)\n3. Listar todas\n4. Modificar\n5. Cancelar\n6. Volver");
        String opt = scanner.nextLine().trim();
        try {
            switch (opt) {
                case "1": buscarReservaPorId(); break;
                case "2": buscarReservaPorTexto(); break;
                case "3": listarReservas(); break;
                case "4": modificarReserva(); break;
                case "5": cancelarReserva(); break;
                case "6": return;
                default: System.out.println("Opcion no valida.");
            }
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    private static void buscarReservaPorId() {
        System.out.print("ID Reserva: "); int id = readInt();
        reservaRepo.findById(id).ifPresentOrElse(r -> System.out.println(r.detailedString()), () -> System.out.println("No encontrada."));
    }

    private static void buscarReservaPorTexto() {
        System.out.print("Texto a buscar en responsable: "); String q = scanner.nextLine().trim().toLowerCase();
        List<Reserva> res = reservaRepo.getAll().stream()
                .filter(r -> r.getResponsable().toLowerCase().contains(q))
                .collect(Collectors.toList());
        if (res.isEmpty()) System.out.println("No se encontraron reservas."); else res.forEach(r -> System.out.println(r.detailedString()));
    }

    private static void listarReservas() {
        System.out.println("Filtros: 1 Todas 2 Activas 3 Canceladas 4 Historicas");
        int f = readInt();
        Predicate<Reserva> pred = r -> true;
        switch (f) {
            case 2: pred = r -> r.getEstado()==Estado.ACTIVA; break;
            case 3: pred = r -> r.getEstado()==Estado.CANCELADA; break;
            case 4: pred = r -> r.getEstado()==Estado.HISTORICA; break;
        }
        System.out.println("Orden: 1 Fecha, 2 Aula, 3 Responsable"); int s = readInt();
        Comparator<Reserva> comp = Comparator.comparing(Reserva::getFecha).thenComparing(Reserva::getInicio);
        if (s==2) comp = Comparator.comparing(r->r.getAula().getNombre()); else if (s==3) comp = Comparator.comparing(Reserva::getResponsable);
        System.out.println("Ascendente? s/n"); String asc = scanner.nextLine().trim(); if (asc.equalsIgnoreCase("n")) comp = comp.reversed();
        reservaRepo.getAll().stream().filter(pred).sorted(comp).forEach(r -> System.out.println(r.detailedString()));
    }

    private static void modificarReserva() {
        System.out.print("ID Reserva a modificar: "); int id = readInt();
        try {
            Reserva r = reservaRepo.findById(id).orElseThrow(() -> new NotFoundException("Reserva no encontrada."));
            System.out.println("Reserva: " + r.detailedString());
            System.out.print("Nuevo responsable (enter mantener): "); String resp = scanner.nextLine().trim(); if (!resp.isEmpty()) r.setResponsable(resp);
            System.out.print("Nueva fecha (yyyy-MM-dd) (enter mantener): "); String f = scanner.nextLine().trim(); if (!f.isEmpty()) r.setFecha(LocalDate.parse(f));
            System.out.print("Nuevo inicio (HH:mm) (enter mantener): "); String i = scanner.nextLine().trim(); if (!i.isEmpty()) r.setInicio(LocalTime.parse(i));
            System.out.print("Nuevo fin (HH:mm) (enter mantener): "); String fi = scanner.nextLine().trim(); if (!fi.isEmpty()) r.setFin(LocalTime.parse(fi));
            // subclasses may have extra fields
            if (r instanceof ReservaClase) {
                System.out.print("Nueva materia (enter mantener): "); String mat = scanner.nextLine().trim(); if (!mat.isEmpty()) ((ReservaClase) r).setMateria(mat);
            } else if (r instanceof ReservaEvento) {
                System.out.print("Nueva descripcion (enter mantener): "); String desc = scanner.nextLine().trim(); if (!desc.isEmpty()) ((ReservaEvento) r).setDescripcion(desc);
            } else if (r instanceof ReservaPractica) {
                System.out.print("Nueva descripcion practica (enter mantener): "); String d = scanner.nextLine().trim(); if (!d.isEmpty()) ((ReservaPractica) r).setDescripcion(d);
            }
            r.validate();
            ensureNoConflict(r);
            reservaRepo.update(r);
            reservaRepo.save();
            System.out.println("Reserva modificada.");
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    private static void cancelarReserva() {
        System.out.print("ID Reserva a cancelar: "); int id = readInt();
        try {
            Reserva r = reservaRepo.findById(id).orElseThrow(() -> new NotFoundException("Reserva no encontrada."));
            r.setEstado(Estado.CANCELADA);
            reservaRepo.update(r);
            reservaRepo.save();
            System.out.println("Reserva cancelada.");
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    // ---------- REPORTES ----------
    private static void mostrarReportes() {
        System.out.println("\n-- REPORTES --");
        System.out.println("1. Top 3 aulas con mas horas reservadas\n2. Ocupacion por tipo de aula\n3. Distribucion por tipo de reserva\n4. Volver");
        String opt = scanner.nextLine().trim();
        switch (opt) {
            case "1": reporteTop3(); break;
            case "2": reporteOcupacionPorTipo(); break;
            case "3": reporteDistribucionPorTipoReserva(); break;
            case "4": return;
            default: System.out.println("Opcion no valida.");
        }
    }

    private static void reporteTop3() {
        Map<Aula, Long> horas = reservaRepo.getAll().stream()
                .filter(r -> r.getEstado()==Estado.ACTIVA)
                .collect(Collectors.groupingBy(Reserva::getAula,
                        Collectors.summingLong(r -> Duration.between(r.getInicio(), r.getFin()).toHours())));
        System.out.println("Top 3 aulas por horas reservadas:");
        horas.entrySet().stream().sorted(Map.Entry.<Aula, Long>comparingByValue().reversed()).limit(3)
                .forEach(e -> System.out.println(e.getKey() + " -> Horas: " + e.getValue()));
    }

    private static void reporteOcupacionPorTipo() {
        Map<TipoAula, Long> ocup = reservaRepo.getAll().stream()
                .filter(r -> r.getEstado()==Estado.ACTIVA)
                .collect(Collectors.groupingBy(r -> r.getAula().getTipo(), Collectors.summingLong(r -> Duration.between(r.getInicio(), r.getFin()).toHours())));
        System.out.println("Ocupacion por Tipo de Aula (horas):");
        for (TipoAula t : TipoAula.values()) System.out.println(t + ": " + ocup.getOrDefault(t, 0L));
    }

    private static void reporteDistribucionPorTipoReserva() {
        Map<String, Long> dist = reservaRepo.getAll().stream()
                .collect(Collectors.groupingBy(r -> r.getClass().getSimpleName(), Collectors.counting()));
        System.out.println("Distribucion por tipo de reserva:");
        dist.forEach((k,v) -> System.out.println(k + ": " + v));
    }

    private static void exportarReportes() {
        System.out.print("Nombre archivo de reporte (ej: reporte.txt): "); String file = scanner.nextLine().trim();
        try (BufferedWriter bw = Files.newBufferedWriter(Paths.get(file))) {
            bw.write("REPORTE - " + LocalDateTime.now().toString() + "\n\n");
            bw.write("Top 3 aulas por horas:\n");
            Map<Aula, Long> horas = reservaRepo.getAll().stream()
                    .filter(r -> r.getEstado()==Estado.ACTIVA)
                    .collect(Collectors.groupingBy(Reserva::getAula,
                            Collectors.summingLong(r -> Duration.between(r.getInicio(), r.getFin()).toHours())));
            horas.entrySet().stream().sorted(Map.Entry.<Aula, Long>comparingByValue().reversed()).limit(3)
                    .forEach(e -> {
                        try { bw.write(e.getKey() + " -> Horas: " + e.getValue() + "\n"); } catch (IOException ex) {}
                    });
            bw.write("\nOcupacion por tipo aula:\n");
            Map<TipoAula, Long> ocup = reservaRepo.getAll().stream()
                    .filter(r -> r.getEstado()==Estado.ACTIVA)
                    .collect(Collectors.groupingBy(r -> r.getAula().getTipo(), Collectors.summingLong(r -> Duration.between(r.getInicio(), r.getFin()).toHours())));
            for (TipoAula t : TipoAula.values()) bw.write(t + ": " + ocup.getOrDefault(t, 0L) + "\n");
            bw.write("\nDistribucion por tipo de reserva:\n");
            Map<String, Long> dist = reservaRepo.getAll().stream().collect(Collectors.groupingBy(r -> r.getClass().getSimpleName(), Collectors.counting()));
            dist.forEach((k,v) -> { try { bw.write(k + ": " + v + "\n"); } catch (IOException ex) {} });
            System.out.println("Reporte exportado a " + file);
        } catch (IOException e) {
            System.out.println("Error al exportar: " + e.getMessage());
        }
    }

    // ---------- UTIL ----------
    private static int readInt() {
        while (true) {
            try { String s = scanner.nextLine().trim(); return Integer.parseInt(s); } catch (NumberFormatException e) { System.out.print("Ingrese un numero valido: "); }
        }
    }

    private static LocalDate readDate(String prompt) {
        while (true) {
            try { System.out.print(prompt); String s = scanner.nextLine().trim(); return LocalDate.parse(s); }
            catch (Exception e) { System.out.println("Formato de fecha invalido. Use yyyy-MM-dd."); }
        }
    }

    private static LocalTime readTime(String prompt) {
        while (true) {
            try { System.out.print(prompt); String s = scanner.nextLine().trim(); return LocalTime.parse(s); }
            catch (Exception e) { System.out.println("Formato de hora invalido. Use HH:mm."); }
        }
    }
}

// --------------------- MODELOS Y REPO ---------------------

enum TipoAula { TEORICA, LABORATORIO, AUDITORIO }

enum TipoEvento { CONFERENCIA, TALLER, REUNION }

enum Estado { ACTIVA, CANCELADA, HISTORICA }

interface Validable { void validate() throws ValidationException; }

class ValidationException extends Exception { public ValidationException(String m) { super(m); } }
class SchedulingConflictException extends Exception { public SchedulingConflictException(String m) { super(m); } }
class NotFoundException extends RuntimeException { public NotFoundException(String m) { super(m); } }

class Aula implements Validable {
    private int id;
    private String nombre;
    private int capacidad;
    private TipoAula tipo;

    public Aula(int id, String nombre, int capacidad, TipoAula tipo) {
        this.id = id; this.nombre = nombre; this.capacidad = capacidad; this.tipo = tipo;
    }
    public void validate() throws ValidationException {
        if (nombre==null || nombre.isEmpty()) throw new ValidationException("Nombre de aula obligatorio.");
        if (capacidad<=0) throw new ValidationException("Capacidad debe ser mayor que 0.");
        if (tipo==null) throw new ValidationException("Tipo de aula obligatorio.");
    }
    public int getId() { return id; }
    public String getNombre() { return nombre; }
    public int getCapacidad() { return capacidad; }
    public TipoAula getTipo() { return tipo; }
    public void setNombre(String n) { this.nombre=n; }
    public void setCapacidad(int c) { this.capacidad=c; }
    public void setTipo(TipoAula t) { this.tipo=t; }
    @Override public String toString() { return "[ID:" + id + "] " + nombre + " (" + tipo + ") Cap:" + capacidad; }
}

abstract class Reserva implements Validable {
    private int id;
    private Aula aula;
    private String responsable;
    private LocalDate fecha;
    private LocalTime inicio;
    private LocalTime fin;
    private Estado estado;

    public Reserva(int id, Aula aula, String responsable, LocalDate fecha, LocalTime inicio, LocalTime fin) {
        this.id=id; this.aula=aula; this.responsable=responsable; this.fecha=fecha; this.inicio=inicio; this.fin=fin; this.estado=Estado.ACTIVA;
    }
    public int getId() { return id; }
    public Aula getAula() { return aula; }
    public String getResponsable() { return responsable; }
    public LocalDate getFecha() { return fecha; }
    public LocalTime getInicio() { return inicio; }
    public LocalTime getFin() { return fin; }
    public Estado getEstado() { return estado; }
    public void setResponsable(String r) { this.responsable=r; }
    public void setFecha(LocalDate d) { this.fecha=d; }
    public void setInicio(LocalTime t) { this.inicio=t; }
    public void setFin(LocalTime t) { this.fin=t; }
    public void setEstado(Estado e) { this.estado=e; }

    @Override
    public void validate() throws ValidationException {
        if (aula==null) throw new ValidationException("Aula no especificada.");
        if (responsable==null || responsable.isEmpty()) throw new ValidationException("Responsable obligatorio.");
        if (fecha==null) throw new ValidationException("Fecha obligatoria.");
        if (inicio==null || fin==null) throw new ValidationException("Horas obligatorias.");
        if (!fin.isAfter(inicio)) throw new ValidationException("Hora fin debe ser despues de inicio.");
    }

    public String briefString() {
        return "[R:"+id+"] " + fecha + " " + inicio + "-" + fin + " Aula:" + aula.getId() + " Resp:" + responsable + " Estado:"+estado;
    }
    public String detailedString() {
        String s = briefString() + " Tipo:" + this.getClass().getSimpleName();
        return s;
    }
}

class ReservaClase extends Reserva {
    private String materia;
    public ReservaClase(int id, Aula aula, String responsable, LocalDate fecha, LocalTime inicio, LocalTime fin, String materia) {
        super(id,aula,responsable,fecha,inicio,fin); this.materia=materia; }
    public String getMateria(){return materia;} public void setMateria(String m){this.materia=m;}
    @Override public void validate() throws ValidationException { super.validate(); if (materia==null||materia.isEmpty()) throw new ValidationException("Materia requerida para reserva de clase."); }
}

class ReservaEvento extends Reserva {
    private TipoEvento tipoEvento;
    private String descripcion;
    public ReservaEvento(int id, Aula aula, String responsable, LocalDate fecha, LocalTime inicio, LocalTime fin, TipoEvento tipoEvento, String descripcion) {
        super(id,aula,responsable,fecha,inicio,fin); this.tipoEvento=tipoEvento; this.descripcion=descripcion; }
    public TipoEvento getTipoEvento(){return tipoEvento;} public String getDescripcion(){return descripcion;} public void setDescripcion(String d){this.descripcion=d;}
    @Override public void validate() throws ValidationException { super.validate(); if (descripcion==null||descripcion.isEmpty()) throw new ValidationException("Descripcion requerida para evento."); }
}

class ReservaPractica extends Reserva {
    private String descripcion;
    public ReservaPractica(int id, Aula aula, String responsable, LocalDate fecha, LocalTime inicio, LocalTime fin, String descripcion) {
        super(id,aula,responsable,fecha,inicio,fin); this.descripcion=descripcion; }
    public String getDescripcion(){return descripcion;} public void setDescripcion(String d){this.descripcion=d;}
    @Override public void validate() throws ValidationException { super.validate(); if (descripcion==null||descripcion.isEmpty()) throw new ValidationException("Descripcion requerida para practica."); }
}

// ---------- Repositorios con persistencia CSV ----------
class AulaRepository {
    private List<Aula> aulas = new ArrayList<>();
    private Path file;
    private int lastId = 0;
    public AulaRepository(String filename) { this.file = Paths.get(filename); }
    public List<Aula> getAll() { return new ArrayList<>(aulas); }
    public Optional<Aula> findById(int id) { return aulas.stream().filter(a->a.getId()==id).findFirst(); }
    public void add(Aula a) { aulas.add(a); if (a.getId()>lastId) lastId=a.getId(); }
    public void update(Aula a) { aulas = aulas.stream().map(x-> x.getId()==a.getId()?a:x).collect(Collectors.toList()); }
    public int nextId() { return ++lastId; }
    public void load() throws IOException {
        if (!Files.exists(file)) return;
        List<String> lines = Files.readAllLines(file);
        for (String l : lines) {
            if (l.trim().isEmpty()) continue;
            // format: id;nombre;capacidad;tipo
            String[] parts = l.split(";");
            int id = Integer.parseInt(parts[0]); String nombre=parts[1]; int cap=Integer.parseInt(parts[2]); TipoAula tipo=TipoAula.valueOf(parts[3]);
            Aula a = new Aula(id,nombre,cap,tipo); aulas.add(a); if (id>lastId) lastId=id;
        }
    }
    public void save() throws IOException {
        List<String> lines = aulas.stream().map(a -> a.getId()+";"+a.getNombre()+";"+a.getCapacidad()+";"+a.getTipo()).collect(Collectors.toList());
        Files.write(file, lines);
    }
}

class ReservaRepository {
    private List<Reserva> reservas = new ArrayList<>();
    private Path file;
    private int lastId = 0;
    public ReservaRepository(String filename) { this.file = Paths.get(filename); }
    public List<Reserva> getAll() { return new ArrayList<>(reservas); }
    public Optional<Reserva> findById(int id) { return reservas.stream().filter(r->r.getId()==id).findFirst(); }
    public void add(Reserva r) { reservas.add(r); if (r.getId()>lastId) lastId=r.getId(); }
    public void update(Reserva r) { reservas = reservas.stream().map(x-> x.getId()==r.getId()?r:x).collect(Collectors.toList()); }
    public int nextId() { return ++lastId; }
    public void load() throws IOException {
        if (!Files.exists(file)) return;
        List<String> lines = Files.readAllLines(file);
        for (String l : lines) {
            if (l.trim().isEmpty()) continue;
            // format: tipo;id;aulaId;responsable;fecha;inicio;fin;estado;extras...
            String[] p = l.split(";");
            String tipo = p[0]; int id = Integer.parseInt(p[1]); int aulaId = Integer.parseInt(p[2]);
            String responsable = p[3]; LocalDate fecha = LocalDate.parse(p[4]); LocalTime inicio = LocalTime.parse(p[5]); LocalTime fin = LocalTime.parse(p[6]); Estado estado = Estado.valueOf(p[7]);
            // Need to find Aula from AulaRepository stored elsewhere - we'll try reading from default file
            Aula aula = findAulaFromFile(aulaId);
            if (aula==null) {
                System.out.println("Aviso: aula con ID " + aulaId + " no encontrada al cargar reservas. Se omite reserva " + id);
                continue;
            }
            Reserva r = null;
            if (tipo.equals("ReservaClase")) { String materia = p[8]; r = new ReservaClase(id,aula,responsable,fecha,inicio,fin,materia); }
            else if (tipo.equals("ReservaEvento")) { TipoEvento te = TipoEvento.valueOf(p[8]); String desc = p[9]; r = new ReservaEvento(id,aula,responsable,fecha,inicio,fin,te,desc); }
            else if (tipo.equals("ReservaPractica")) { String desc = p[8]; r = new ReservaPractica(id,aula,responsable,fecha,inicio,fin,desc); }
            if (r!=null) { r.setEstado(estado); reservas.add(r); if (id>lastId) lastId=id; }
        }
    }
    private Aula findAulaFromFile(int aulaId) {
        // quick hack: try to read aulas.csv in same directory
        Path p = Paths.get("aulas.csv");
        if (!Files.exists(p)) return null;
        try {
            List<String> lines = Files.readAllLines(p);
            for (String l : lines) {
                if (l.trim().isEmpty()) continue;
                String[] parts = l.split(";"); int id = Integer.parseInt(parts[0]); if (id==aulaId) return new Aula(id, parts[1], Integer.parseInt(parts[2]), TipoAula.valueOf(parts[3]));
            }
        } catch (IOException e) {}
        return null;
    }
    public void save() throws IOException {
        List<String> lines = new ArrayList<>();
        for (Reserva r : reservas) {
            String base = r.getClass().getSimpleName() + ";" + r.getId() + ";" + r.getAula().getId() + ";" + r.getResponsable() + ";" + r.getFecha() + ";" + r.getInicio() + ";" + r.getFin() + ";" + r.getEstado();
            if (r instanceof ReservaClase) { base += ";" + ((ReservaClase) r).getMateria(); }
            else if (r instanceof ReservaEvento) { base += ";" + ((ReservaEvento) r).getTipoEvento() + ";" + ((ReservaEvento) r).getDescripcion(); }
            else if (r instanceof ReservaPractica) { base += ";" + ((ReservaPractica) r).getDescripcion(); }
            lines.add(base);
        }
        Files.write(file, lines);
    }
}

