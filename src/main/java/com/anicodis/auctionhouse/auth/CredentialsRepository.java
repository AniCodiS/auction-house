package com.anicodis.auctionhouse.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface CredentialsRepository extends JpaRepository<Credentials, Long> {

    Optional<Credentials> findByEmail(String email);
}
