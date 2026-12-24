// 실행: mvn -B -pl sensitive-mask-core package -DskipTests
//       java -cp sensitive-mask-core/target/classes examples/MaskDemo.java
import io.github.choinchan.sensitivemask.Masker;

public class MaskDemo {
    public static void main(String[] args) {
        Masker masker = Masker.defaults();
        System.out.println(masker.mask("주민번호 900101-1234567, 카드 4111 1111 1111 1111"));
        System.out.println(masker.mask("연락처 010-1234-5678 / mail user@example.com"));
        System.out.println(masker.mask("주문번호 ORD-20241224-0001 금액 1,234,567원 (그대로 남음)"));
    }
}
