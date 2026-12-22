package dev.lens;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LanguageTest {
    @Test void explicitFiltersArePreserved() {
        var q=Language.parse(Interpreter.compose("Top 4 airlines from JFK in March 2024","FLIGHTS","AIRLINE"));
        assertEquals(4,q.limit());
        assertEquals(2,q.filters().size());
        assertEquals("JFK",q.filters().getLast().value());
        assertFalse(Constraints.forModel("Monthly totals in March 2024").contains("March"));
        assertThrows(IllegalArgumentException.class,()->Interpreter.compose("Flights in 2025","FLIGHTS","MONTH"));
        assertThrows(IllegalArgumentException.class,()->Interpreter.compose("Unknown","UNSUPPORTED","MONTH"));
    }
    @Test void everyExampleCompiles() {
        Interpreter.examples.values().forEach(q->Language.compile(Language.parse(q)));
    }
    @Test void filtersAreBound() {
        var s=Language.compile(Language.parse("arrival by airline where origin=JFK and month=2024-02 min 30 asc limit 5"));
        assertFalse(s.sql().contains("JFK"));
        assertEquals("JFK",s.args().getFirst());
        assertEquals("2024-03-01",s.args().get(2).toString());
        assertEquals(5,s.args().getLast());
    }
    @Test void invalidInputs() {
        for(String suffix:new String[]{";"," LIMIT 0"," LIMIT 51"," WHERE MONTH=2024-04"," WHERE ORIGIN='JFK'",
                " WHERE ORIGIN=JFK AND ORIGIN=ORD"," MIN -1"," WHERE AIRLINE=DELTA"," UNION SELECT 1"})
            assertThrows(IllegalArgumentException.class,()->Language.parse("flights by month"+suffix));
    }
    @Test void rangesAndDimensions() {
        for(var metric:Language.Measure.values()) for(var dim:Language.Dimension.values())
            assertEquals(metric,Language.parse(metric+" BY "+dim).measure());
    }
}
