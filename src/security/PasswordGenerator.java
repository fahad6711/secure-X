package security;

import java.security.SecureRandom;

public class PasswordGenerator {

    private static final String CHARS =
            "abcdefghijklmnopqrstuvwxyz" +
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ" +
            "0123456789" +
            "!@#$%^&*()_-+=<>?";

    private static SecureRandom random = new SecureRandom();

    public static String generate(int length) {

        StringBuilder pass = new StringBuilder();

        for (int i = 0; i < length; i++) {

            int index = random.nextInt(CHARS.length());

            pass.append(CHARS.charAt(index));
        }

        return pass.toString();
    }
}
