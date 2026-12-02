package ru.despitechernobyl.core.economy;

/**
 * Денежный баланс игрока в рублях (чистые правила без Minecraft).
 * Баланс не может быть отрицательным.
 */
public final class MoneyBalance {

    private long balance;

    public MoneyBalance() {
        this(0L);
    }

    public MoneyBalance(long initialBalance) {
        this.balance = Math.max(0L, initialBalance);
    }

    public long getBalance() {
        return balance;
    }

    public void setBalance(long amount) {
        this.balance = Math.max(0L, amount);
    }

    /** Начисляет сумму (> 0) на счёт с защитой от переполнения long. */
    public boolean add(long amount) {
        if (amount <= 0L) {
            return false;
        }
        if (balance > Long.MAX_VALUE - amount) {
            balance = Long.MAX_VALUE;
        } else {
            balance += amount;
        }
        return true;
    }

    public boolean canAfford(long cost) {
        return cost >= 0L && balance >= cost;
    }

    /** Списывает сумму (> 0), если средств хватает. */
    public boolean spend(long cost) {
        if (cost <= 0L || balance < cost) {
            return false;
        }
        balance -= cost;
        return true;
    }

    /** Форматирует сумму для показа в чате и интерфейсе: например, "1 500 руб.". */
    public static String format(long amount) {
        long safe = Math.max(0L, amount);
        String digits = Long.toString(safe);
        StringBuilder sb = new StringBuilder(digits.length() + 8);
        int len = digits.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) {
                sb.append(' ');
            }
            sb.append(digits.charAt(i));
        }
        sb.append(" руб.");
        return sb.toString();
    }
}
