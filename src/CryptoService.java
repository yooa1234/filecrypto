import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.util.Arrays;
import java.io.*;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

// 파일 암호화·복호화 클래스 (AES-256-GCM + PBKDF2)
// .enc 파일 구조: [솔트 16바이트][IV 12바이트][암호문 + 태그 16바이트]
public class CryptoService {

    private static final int SALT_LEN = 16;        // 솔트 길이 (바이트)
    private static final int IV_LEN = 12;          // IV 길이 (바이트)
    private static final int TAG_BITS = 128;       // 인증 태그 길이 (비트)
    private static final int KEY_BITS = 256;       // AES 키 길이 (비트)
    private static final int ITERATIONS = 600_000; // PBKDF2 반복 횟수

    public static final String ENC_EXT = ".enc";   // 암호화 파일 확장자

    private static final SecureRandom RANDOM = new SecureRandom(); // 솔트·IV 생성용 난수 생성기

    // 비밀번호 + 솔트로 AES 키 생성
    private static SecretKeySpec deriveKey(char[] password, byte[] salt)
            throws GeneralSecurityException {
        // PBKDF2(HMAC-SHA256)로 비밀번호와 솔트를 60만 번 반복 계산해 256비트 키를 만듦
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, KEY_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] keyBytes = factory.generateSecret(spec).getEncoded();
            SecretKeySpec key = new SecretKeySpec(keyBytes, "AES");  // 계산된 바이트를 AES 키로 포장
            Arrays.fill(keyBytes, (byte) 0);                          // 사용한 키 바이트 삭제
            return key;
        }
        finally {
            spec.clearPassword();                                     // 복사된 비밀번호 삭제
        }
    }

    // 파일 암호화 후 [솔트][IV][암호문+태그] 순서로 저장
    public static void encrypt(File in, File out, char[] password)
    		throws IOException, GeneralSecurityException {
        byte[] plain = Files.readAllBytes(in.toPath());

        // 파일마다 새 솔트, 암호화마다 새 IV를 무작위로 생성
        byte[] salt = new byte[SALT_LEN];
        byte[] iv = new byte[IV_LEN];
        RANDOM.nextBytes(salt);
        RANDOM.nextBytes(iv);

        // AES-GCM 암호화: 결과는 암호문 뒤에 인증 태그 16바이트가 붙은 형태
        SecretKeySpec key = deriveKey(password, salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        byte[] encrypted = cipher.doFinal(plain);

        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(salt);
            fos.write(iv);
            fos.write(encrypted);
        }
    }

    // .enc 파일을 복호화해 저장 (비밀번호가 틀리거나 파일이 변조되면 AEADBadTagException)
    public static void decrypt(File in, File out, char[] password)
            throws IOException, GeneralSecurityException {
        byte[] data = Files.readAllBytes(in.toPath());
        if (data.length < SALT_LEN + IV_LEN + TAG_BITS / 8) {
            throw new IOException("올바른 암호화 파일이 아닙니다 (너무 짧음)");
        }

        // 파일에서 솔트, IV, 암호문+태그를 순서대로 분리
        byte[] salt = Arrays.copyOfRange(data, 0, SALT_LEN);
        byte[] iv = Arrays.copyOfRange(data, SALT_LEN, SALT_LEN + IV_LEN);
        byte[] body = Arrays.copyOfRange(data, SALT_LEN + IV_LEN, data.length);

        // 저장된 솔트로 같은 키를 다시 만들고, doFinal에서 태그를 검사한 뒤 맞을 때만 복호화
        SecretKeySpec key = deriveKey(password, salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        byte[] plain = cipher.doFinal(body);

        Files.write(out.toPath(), plain);
    }

    // 출력 파일 결정: 암호화는 .enc 붙이기, 복호화는 .enc 떼기, 같은 이름이 있으면 번호 붙이기
    public static File makeOutputFile(File in, boolean encryptMode) {
        File dir = in.getAbsoluteFile().getParentFile();
        String name = in.getName();

        String outName;
        if (encryptMode) {
            outName = name + ENC_EXT;
        }
        else if (name.endsWith(ENC_EXT)) {
            outName = name.substring(0, name.length() - ENC_EXT.length());
        }
        else {
            outName = name + ".decrypted";
        }
        File out = new File(dir, outName);
        int dot = outName.lastIndexOf('.');
        String stem = (dot > 0) ? outName.substring(0, dot) : outName;
        String ext = (dot > 0) ? outName.substring(dot) : "";
        for (int n = 1; out.exists(); n++) {
            out = new File(dir, stem + "(" + n + ")" + ext);
        }
        return out;
    }
}
