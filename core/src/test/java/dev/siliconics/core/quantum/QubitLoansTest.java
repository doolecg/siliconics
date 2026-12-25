package dev.siliconics.core.quantum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class QubitLoansTest {
    private final QubitLoans<String> loans = new QubitLoans<>();

    @Test void endsUnlessAskedForAgain() {
        assertTrue(loans.ask("a", "x", 10, 100, 0));
        loans.settle(100, 40);
        assertEquals(10, loans.lent());
        loans.settle(100, 41);
        assertEquals(0, loans.lent());
    }
    @Test void renewingKeepsItsPlace() {
        loans.ask("a", "x", 10, 100, 0);
        loans.ask("b", "x", 10, 100, 1);
        loans.ask("a", "x", 10, 100, 30);
        assertEquals(List.of("a", "b"), loans.all().stream().map(QubitLoans.Loan::holder).toList());
    }
    @Test void newestEndsFirst() {
        loans.ask("a", "x", 60, 100, 0);
        loans.ask("b", "x", 40, 100, 1);
        loans.settle(70, 2);
        assertTrue(loans.holds("a"));
        assertFalse(loans.holds("b"));
    }
    @Test void noRoomGivesNothing() {
        loans.ask("a", "x", 60, 100, 0);
        assertFalse(loans.ask("b", "x", 41, 100, 0));
        assertEquals(60, loans.lent());
    }
    @Test void changedAmountCountsOnce() {
        loans.ask("a", "x", 60, 100, 0);
        assertTrue(loans.ask("a", "x", 100, 100, 1));
        assertEquals(100, loans.lent());
    }
    @Test void refusalEndsTheOldLoan() {
        loans.ask("a", "x", 60, 100, 0);
        assertFalse(loans.ask("a", "x", 101, 100, 1));
        assertFalse(loans.holds("a"));
    }
}
