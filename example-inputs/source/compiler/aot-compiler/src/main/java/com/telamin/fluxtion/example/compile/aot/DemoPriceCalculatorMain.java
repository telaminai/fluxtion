package com.telamin.fluxtion.example.compile.aot;



import com.telamin.fluxtion.example.compile.aot.generated.PriceLadderProcessor;
import com.telamin.fluxtion.example.compile.aot.node.PriceDistributor;
import com.telamin.fluxtion.example.compile.aot.pricer.PriceLadder;

import java.util.Random;

// docs:start example-demo-price-calculator-main
public class DemoPriceCalculatorMain {

    public static void main(String[] args) {
        PriceLadderProcessor priceProcessor = new PriceLadderProcessor();
        priceProcessor.init();

        PriceDistributor priceDistributor = new PriceDistributor();
        priceProcessor.setPriceDistributor(priceDistributor);
        //set some skew and max levels
        priceProcessor.setSkew(10);
        priceProcessor.setLevels(4);


        PriceLadder priceLadderIn = samplePriceLadder();
        System.out.println("Input PriceLadder : " + priceLadderIn);
        priceProcessor.newPriceLadder(priceLadderIn);

        System.out.println("Output PriceLadder: " + priceDistributor.getPriceLadder());
        priceProcessor.tearDown();

    }

    public static PriceLadder samplePriceLadder() {
        PriceLadder ladder = new PriceLadder();
        for (int i = 0; i < 5; i++) {
            ladder.getBidPrices()[i] = 1000 - i * 10;
            ladder.getAskPrices()[i] = 1100 + i * 10;
            ladder.getBidSizes()[i] = 100 + i;
            ladder.getAskSizes()[i] = 200 + i;
        }
        return ladder;
    }

    public static PriceLadder nextRandomPriceLadder() {
        PriceLadder priceLadder = new PriceLadder();
        Random r = new Random();

        int[] bidPrice = priceLadder.getBidPrices();
        bidPrice[0] = 1240 - (r.nextInt(100) + 10);
        bidPrice[1] = bidPrice[0] - (r.nextInt(100) + 10);
        bidPrice[2] = bidPrice[1] - (r.nextInt(100) + 10);
        bidPrice[3] = bidPrice[2] - (r.nextInt(100) + 10);
        bidPrice[4] = bidPrice[3] - (r.nextInt(100) + 10);

        int[] askPrice = priceLadder.getAskPrices();
        askPrice[0] = 1380 + (r.nextInt(100) + 10);
        askPrice[1] = askPrice[0] + (r.nextInt(100) + 10);
        askPrice[2] = askPrice[1] + (r.nextInt(100) + 10);
        askPrice[3] = askPrice[2] + (r.nextInt(100) + 10);
        askPrice[4] = askPrice[3] + (r.nextInt(100) + 10);

        int[] bidSize = priceLadder.getBidSizes();
        bidSize[0] = 100 + r.nextInt(100);
        bidSize[1] = 100 + r.nextInt(100);
        bidSize[2] = 100 + r.nextInt(100);
        bidSize[3] = 100 + r.nextInt(100);
        bidSize[4] = 100 + r.nextInt(100);

        int[] askSize = priceLadder.getAskSizes();
        askSize[0] = 100 + r.nextInt(100);
        askSize[1] = 100 + r.nextInt(100);
        askSize[2] = 100 + r.nextInt(100);
        askSize[3] = 100 + r.nextInt(100);
        askSize[4] = 100 + r.nextInt(100);

        return priceLadder;
    }

    public static PriceLadder[] generateRandomPriceLadders(int count) {
        PriceLadder[] priceLadders = new PriceLadder[count];
        for (int i = 0; i < count; i++) {
            priceLadders[i] = nextRandomPriceLadder();
        }
        return priceLadders;
    }
}
// docs:end example-demo-price-calculator-main
