import java.security.PublicKey;
import java.util.*;

/**
 * TxHandler
 *
 * Validates transactions against a UTXOPool and applies all valid txs.
 * Rules:
 *  (1) All outputs claimed by tx inputs are in the current UTXO pool.
 *  (2) The signatures on each input are valid for the claimed output's public key.
 *  (3) No UTXO is claimed multiple times by the same transaction.
 *  (4) All output values are non-negative.
 *  (5) Sum(inputs) >= Sum(outputs).
 *
 * handleTxs() repeatedly accepts any tx that is valid under the *current* pool,
 * updating the pool as it goes, until no more txs can be accepted.
 */
public class TxHandler {

    private UTXOPool utxoPool; // working pool

    /** Make a defensive copy of the given UTXOPool. */
    public TxHandler(UTXOPool utxoPool) {
        this.utxoPool = new UTXOPool(utxoPool);
    }

    /** Defensive copy accessor for downstream components (e.g., BlockChain). */
    public UTXOPool getUTXOPool() {
        return new UTXOPool(utxoPool);
    }

    /** Return true iff tx meets all validity rules against the *current* pool. */
    public boolean isValidTx(Transaction tx) {
        if (tx == null) return false;

        double inputSum = 0.0;
        double outputSum = 0.0;
        Set<UTXO> claimed = new HashSet<>();

        // (1), (2), (3) — inputs
        for (int i = 0; i < tx.numInputs(); i++) {
            Transaction.Input in = tx.getInput(i);
            if (in == null || in.prevTxHash == null) return false;

            UTXO utxo = new UTXO(in.prevTxHash, in.outputIndex);
            // (1) must exist
            if (!utxoPool.contains(utxo)) return false;

            // fetch referenced output + owner
            Transaction.Output prevOut = utxoPool.getTxOutput(utxo);
            PublicKey owner = prevOut.address;

            // (2) verify signature of this input
            byte[] msg = tx.getRawDataToSign(i);
            if (in.signature == null || !Crypto.verifySignature(owner, msg, in.signature)) {
                return false;
            }

            // (3) no double-claims within the tx
            if (claimed.contains(utxo)) return false;
            claimed.add(utxo);

            inputSum += prevOut.value;
        }

        // (4) outputs non-negative
        for (int j = 0; j < tx.numOutputs(); j++) {
            Transaction.Output out = tx.getOutput(j);
            if (out == null) return false;
            if (out.value < 0) return false;
            outputSum += out.value;
        }

        // (5) input sum >= output sum
        if (inputSum + 1e-12 < outputSum) return false;

        return true;
    }

    /**
     * Repeatedly accept any valid transactions, updating the pool as we go.
     * Returns the array of accepted transactions.
     */
    public Transaction[] handleTxs(Transaction[] possibleTxs) {
        if (possibleTxs == null) return new Transaction[0];
        List<Transaction> pending = new ArrayList<>(Arrays.asList(possibleTxs));
        List<Transaction> accepted = new ArrayList<>();

        boolean progress = true;
        while (progress) {
            progress = false;
            Iterator<Transaction> it = pending.iterator();
            while (it.hasNext()) {
                Transaction tx = it.next();
                if (isValidTx(tx)) {
                    // Apply tx: remove spent UTXOs, add new UTXOs
                    for (int i = 0; i < tx.numInputs(); i++) {
                        Transaction.Input in = tx.getInput(i);
                        UTXO utxo = new UTXO(in.prevTxHash, in.outputIndex);
                        utxoPool.removeUTXO(utxo);
                    }
                    byte[] h = tx.getHash();
                    for (int j = 0; j < tx.numOutputs(); j++) {
                        UTXO nu = new UTXO(h, j);
                        utxoPool.addUTXO(nu, tx.getOutput(j));
                    }

                    accepted.add(tx);
                    it.remove();
                    progress = true;
                }
            }
        }

        return accepted.toArray(new Transaction[0]);
    }
}
