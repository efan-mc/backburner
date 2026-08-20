import com.efang.TitleNormaliser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TitleNormaliserTest {

    @Test
    void lowerCaseAndCollapseWhitespace() {
        assertEquals("the green mile", TitleNormaliser.normalise("    The   Green Mile"));
    }

}
