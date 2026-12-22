/** Generates a throwaway signing key pair (no passphrase) with the CNSF jar's own generator. */
public class MakeTestKey {
    public static void main(String[] args) throws Exception {
        String dir = args[0];
        new myKeyRingGenerator("Test Key <test@example.invalid>", dir + "/test-private.asc", dir + "/test-public.asc");
    }
}
