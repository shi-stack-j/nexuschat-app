package com.shiv.chat_bakend.repository;

import com.shiv.chat_bakend.model.MediaEn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MediaRepo extends JpaRepository<MediaEn,Long> {
}
