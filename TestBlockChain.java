import java.security.*;
import java.util.*;

public class TestBlockChain {

    private static KeyPair genKey() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        return keyGen.generateKeyPair();
    }

    public static void main(String[] args) throws Exception {
        KeyPair kA = genKey();
        KeyPair kB = genKey();
        KeyPair kC = genKey();

        Block genesis = new Block(null, kA.getPublic());
        genesis.finalize();

        BlockChain bc = new BlockChain(genesis);

        // Valid spend of genesis coinbase
        Transaction spend = new Transaction();
        byte[] cbHash = genesis.getCoinbase().getHash();
        spend.addInput(cbHash, 0);
        spend.addOutput(10.0, kB.getPublic());
        byte[] raw = spend.getRawDataToSign(0);
        byte[] sig = Crypto.sign(kA.getPrivate(), raw);
        spend.addSignature(sig, 0);
        spend.finalize();

        bc.addTransaction(spend);

        Block b1 = new Block(genesis.getHash(), kC.getPublic());
        b1.addTransaction(spend);
        b1.finalize();
        if (!bc.addBlock(b1)) throw new RuntimeException("Failed to add child block with valid tx");

        // Competing child at same height
        Block b1b = new Block(genesis.getHash(), kB.getPublic());
        b1b.finalize();
        if (!bc.addBlock(b1b)) throw new RuntimeException("Failed to add sibling block");

        // Tie should pick oldest (b1)
        if (!bc.getMaxHeightBlock().equals(b1)) {
            throw new RuntimeException("Oldest tie-break failed");
        }

        // Grow chain and test cutoff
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
