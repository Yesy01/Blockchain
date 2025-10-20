import java.security.*;

public class TestBlockChain {

    private static KeyPair genKey() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA"); // Use "EC" if your Crypto uses ECDSA
        keyGen.initialize(2048);                                       // For EC, use 256
        return keyGen.generateKeyPair();
    }

    // Local signing helper to match Crypto.verifySignature(...)
    private static byte[] sign(PrivateKey sk, byte[] msg) throws Exception {
        Signature s = Signature.getInstance("SHA256withRSA"); // Change to "SHA256withECDSA" if needed
        s.initSign(sk);
        s.update(msg);
        return s.sign();
    }

    public static void main(String[] args) throws Exception {
        KeyPair kA = genKey();
        KeyPair kB = genKey();
        KeyPair kC = genKey();

        // GENESIS (coinbase pays A)
        Block genesis = new Block(null, kA.getPublic());
        genesis.finalize();

        BlockChain bc = new BlockChain(genesis);

        // Valid spend: A -> B (10) from genesis coinbase
        Transaction spend = new Transaction();
        byte[] cbHash = genesis.getCoinbase().getHash();
        spend.addInput(cbHash, 0);
        spend.addOutput(10.0, kB.getPublic());
        byte[] raw = spend.getRawDataToSign(0);
        byte[] sig = sign(kA.getPrivate(), raw);
        spend.addSignature(sig, 0);
        spend.finalize();

        bc.addTransaction(spend);

        // Child block includes the spend
        Block b1 = new Block(genesis.getHash(), kC.getPublic());
        b1.addTransaction(spend);
        b1.finalize();
        if (!bc.addBlock(b1)) throw new RuntimeException("Failed to add valid child block");

        // Competing child at same height (no tx)
        Block b1b = new Block(genesis.getHash(), kB.getPublic());
        b1b.finalize();
        if (!bc.addBlock(b1b)) throw new RuntimeException("Failed to add competing child block");

        // Oldest-at-max-height should be b1
        if (!bc.getMaxHeightBlock().equals(b1)) {
            throw new RuntimeException("Oldest tie-break failed");
        }

        // Grow chain beyond cutoff and test deep rejection
        Block tip = b1;
        for (int i = 0; i < BlockChain.CUT_OFF_AGE + 2; i++) {
            Block nx = new Block(tip.getHash(), kA.getPublic());
            nx.finalize();
            if (!bc.addBlock(nx)) throw new RuntimeException("Chain growth failed at i=" + i);
            tip = nx;
        }

        Block tooDeep = new Block(genesis.getHash(), kA.getPublic());
        tooDeep.finalize();
        if (bc.addBlock(tooDeep)) throw new RuntimeException("Accepted too-deep block");

        System.out.println("[PASS] TestBlockChain completed.");
    }
}
