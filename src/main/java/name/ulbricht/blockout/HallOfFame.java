package name.ulbricht.blockout;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import java.util.stream.Collectors;

/// The ten best scores of every setup, stored in a preferences node.
///
/// Each setup is one key (its [Setup#id]); the value holds one `score;date;name` line per entry.
/// Ten entries with names of at most [#NAME_LENGTH] characters stay far below
/// [Preferences#MAX_VALUE_LENGTH].
final class HallOfFame {

    static final int SIZE = 10;
    static final int NAME_LENGTH = 10;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yy");

    record Entry(String name, long score, String date) {
    }

    private final Preferences node;
    private final Map<Integer, List<Entry>> tables = new HashMap<>();

    HallOfFame(final Preferences node) {
        this.node = node;
        load();
    }

    List<Entry> entries(final Setup setup) {
        return List.copyOf(this.tables.getOrDefault(setup.id(), List.of()));
    }

    long highScore(final Setup setup) {
        final var list = this.tables.get(setup.id());
        return list == null || list.isEmpty() ? 0 : list.getFirst().score();
    }

    /// Rank (0-based) the score would get, or -1 if it does not make it into the list.
    int rank(final Setup setup, final long score) {
        if (score <= 0) {
            return -1;
        }
        final var list = this.tables.getOrDefault(setup.id(), List.of());
        for (var i = 0; i < list.size(); i++) {
            if (score > list.get(i).score()) {
                return i;
            }
        }
        return list.size() < SIZE ? list.size() : -1;
    }

    /// Inserts a placeholder entry and returns its rank; the name is set later with [#rename].
    int insert(final Setup setup, final long score) {
        final var rank = rank(setup, score);
        if (rank < 0) {
            return -1;
        }
        final var list = this.tables.computeIfAbsent(setup.id(), _ -> new ArrayList<>());
        list.add(rank, new Entry("", score, LocalDate.now().format(DATE)));
        trim(list);
        return rank;
    }

    void rename(final Setup setup, final int rank, final String name) {
        final var list = this.tables.get(setup.id());
        final var e = list.get(rank);
        list.set(rank, new Entry(name.isBlank() ? "Anonymous" : name.strip(), e.score(), e.date()));
        save(setup.id(), list);
    }

    /// Reads all tables. Damaged keys and lines are skipped, so they do not affect the others.
    private void load() {
        try {
            for (final var key : this.node.keys()) {
                try {
                    this.tables.put(Integer.parseInt(key), parse(this.node.get(key, "")));
                } catch (final NumberFormatException e) {
                    reportUnreadable(e);
                }
            }
        } catch (final BackingStoreException e) {
            reportUnreadable(e);
        }
    }

    private List<Entry> parse(final String value) {
        final var list = new ArrayList<Entry>();
        for (final var line : value.split("\n")) {
            final var f = line.split(";", 3);
            if (f.length == 3) {
                try {
                    final var name = f[2].substring(0, Math.min(f[2].length(), NAME_LENGTH));
                    final var score = Long.parseLong(f[0]);
                    if (score > 0) {
                        list.add(new Entry(name, score, f[1]));
                    }
                } catch (final NumberFormatException e) {
                    reportUnreadable(e);
                }
            }
        }
        list.sort(Comparator.comparingLong(Entry::score).reversed());
        trim(list);
        return list;
    }

    private void reportUnreadable(final Exception e) {
        System.err.println("Cannot read hall of fame " + this.node.absolutePath() + ": " + e);
    }

    private static void trim(final List<Entry> list) {
        while (list.size() > SIZE) {
            list.removeLast();
        }
    }

    private void save(final int id, final List<Entry> list) {
        this.node.put(Integer.toString(id), list.stream()
                .map(e -> e.score() + ";" + e.date() + ";" + e.name())
                .collect(Collectors.joining("\n")));
        try {
            this.node.flush();
        } catch (final BackingStoreException e) {
            System.err.println("Cannot write hall of fame " + this.node.absolutePath() + ": " + e);
        }
    }
}
