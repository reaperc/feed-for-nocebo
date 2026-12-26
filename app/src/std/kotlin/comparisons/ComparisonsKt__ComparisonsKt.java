package kotlin.comparisons;

import java.util.Comparator;
import kotlin.jvm.functions.Function1;

/**
 * Stands in for the class of this name in Kotlin's library, which this build can't turn into Android code. Every
 * sorted list in the app needs it: without it, sorting two things ends in an error on a phone.
 */
@SuppressWarnings({"unchecked", "rawtypes"})
class ComparisonsKt__ComparisonsKt {
    public static <T extends Comparable<?>> int compareValues(T a, T b) {
        if (a == b) return 0;
        if (a == null) return -1;
        if (b == null) return 1;
        return ((Comparable) a).compareTo(b);
    }

    public static <T> int compareValuesBy(T a, T b, Function1<? super T, ? extends Comparable<?>>... by) {
        for (Function1<? super T, ? extends Comparable<?>> f : by) {
            int found = compareValues((Comparable) f.invoke(a), (Comparable) f.invoke(b));
            if (found != 0) return found;
        }
        return 0;
    }

    public static <T> Comparator<T> compareBy(final Function1<? super T, ? extends Comparable<?>>... by) {
        return new Comparator<T>() {
            @Override public int compare(T a, T b) { return compareValuesBy(a, b, by); }
        };
    }

    private static <T> Comparator<T> two(final Comparator<T> first, final Comparator<? super T> next, final boolean down) {
        return new Comparator<T>() {
            @Override public int compare(T a, T b) {
                int found = first.compare(a, b);
                return found != 0 ? found : down ? next.compare(b, a) : next.compare(a, b);
            }
        };
    }

    public static <T> Comparator<T> then(Comparator<T> first, Comparator<? super T> next) { return two(first, next, false); }
    public static <T> Comparator<T> thenDescending(Comparator<T> first, Comparator<? super T> next) { return two(first, next, true); }

    private static <T> Comparator<T> nulls(final Comparator<? super T> rest, final int nothing) {
        return new Comparator<T>() {
            @Override public int compare(T a, T b) {
                return a == b ? 0 : a == null ? nothing : b == null ? -nothing : rest.compare(a, b);
            }
        };
    }

    public static <T> Comparator<T> nullsFirst(Comparator<? super T> rest) { return nulls(rest, -1); }
    public static <T> Comparator<T> nullsLast(Comparator<? super T> rest) { return nulls(rest, 1); }
    public static <T extends Comparable<? super T>> Comparator<T> naturalOrder() { return (Comparator<T>) NaturalOrderComparator.INSTANCE; }
    public static <T extends Comparable<? super T>> Comparator<T> reverseOrder() { return (Comparator<T>) ReverseOrderComparator.INSTANCE; }

    public static <T> Comparator<T> reversed(Comparator<T> order) {
        if (order instanceof ReversedComparator) return ((ReversedComparator<T>) order).getComparator();
        if (order == (Comparator) NaturalOrderComparator.INSTANCE) return (Comparator<T>) ReverseOrderComparator.INSTANCE;
        if (order == (Comparator) ReverseOrderComparator.INSTANCE) return (Comparator<T>) NaturalOrderComparator.INSTANCE;
        return new ReversedComparator<T>(order);
    }
}
