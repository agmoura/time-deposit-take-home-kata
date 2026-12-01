package org.ikigaidigital.timedeposit;

import java.util.Arrays;
import java.util.stream.Stream;
import org.springframework.boot.SpringApplication;

/** Local run with a PostgreSQL container and demo data: {@code mvn spring-boot:test-run}. */
public class TestTimeDepositApplication {

    public static void main(String[] args) {
        String[] withDemo = Stream.concat(Arrays.stream(args), Stream.of("--spring.profiles.active=demo"))
                .toArray(String[]::new);

        SpringApplication.from(TimeDepositApplication::main)
                .with(PostgresContainerConfiguration.class)
                .run(withDemo);
    }
}
