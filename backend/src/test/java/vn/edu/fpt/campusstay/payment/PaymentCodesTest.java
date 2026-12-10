package vn.edu.fpt.campusstay.payment;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentCodesTest {

    @Test
    void findsTheCodeAfterTheSevqrKeyword_withOrWithoutSpace() {
        assertThat(PaymentService.codes("CT DEN:932T26C0HR92M1XS SEVQR CS00000045")).containsExactly("CS00000045");
        assertThat(PaymentService.codes("SEVQRCS00000045 chuyen tien")).containsExactly("CS00000045");
    }
}
