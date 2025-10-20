import java.security.*;

public class TestTxHandler {

    private static KeyPair genKey() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA"); // Use "EC" if ECDSA
        keyGen.initialize(2048);                                       // For EC, use 256
        return keyGen.generateKeyPair();
    }

    private static byte[] sign(PrivateKey sk, byte[] msg) throws Exception {
        Signature s = Signature.getInstance("SHA256withRSA"); // Change to "SHA256withECDSA" if needed
        s.initSign(sk);
        s.update(msg);
        return s.sign();
    }

    private static Transaction buildSpend(byte[] prevHash, int index, PrivateKey sk, PublicKey to, double value) throws Exception {
        Transaction tx = new Transaction();
        tx.addInput(prevHash, index);
        tx.addOutput(value, to);
        byte[] raw = tx.getRawDataToSign(0);
        byte[] sig = sign(sk, raw);
        tx.addSignature(sig, 0);
        tx.finalize();
        return tx;
    }

    public static void main(String[] args) throws Exception {
        // Keys
        KeyPair A = genKey();
        KeyPair B = genKey();

        // Build a "coinbase-like" UTXO owned by A
        Transaction coinbase = new Transaction();
        coinbase.addOutput(25.0, A.getPublic());
        coinbase.finalize();

        UTXOPool pool = new UTXOPool();
        UTXO u = new UTXO(coinbase.getHash(), 0);
        pool.addUTXO(u, coinbase.getOutput(0));

        TxHandler h = new TxHandler(pool);

        // Valid spend: A -> B (10)
        Transaction spend = buildSpend(coinbase.getHash(), 0, A.getPrivate(), B.getPublic(), 10.0);
        Transaction[] accepted = h.handleTxs(new Transaction[]{spend});
        if (accepted.length != 1) {
            throw new RuntimeException("Valid spend was not accepted");
        }

        // Invalid: double-spend the original UTXO (already spent)
        Transaction badDouble = buildSpend(coinbase.getHash(), 0, A.getPrivate(), B.getPublic(), 5.0);
        Transaction[] accepted2 = h.handleTxs(new Transaction[]{badDouble});
        if (accepted2.length != 0) {
            throw new RuntimeException("Double-spend was accepted");
        }

        // Invalid: negative output (also would fail signature on referenced input if changed)
        Transaction neg = new Transaction();
        neg.addInput(accepted[0].getHash(), 0); // wrong input/signature pairing
        neg.addOutput(-1.0, A.getPublic());
        neg.finalize();
        Transaction[] accepted3 = h.handleTxs(new Transaction[]{neg});
        if (accepted3.length != 0) {
            throw new RuntimeException("Negative-output tx was accepted");
        }

        System.out.println("[PASS] TestTxHandler completed.");
    }
}
