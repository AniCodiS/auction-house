package com.anicodis.auctionhouse;

import org.springframework.boot.SpringApplication;

public class TestAuctionHouseApplication {

	public static void main(String[] args) {
		SpringApplication.from(AuctionHouseApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
