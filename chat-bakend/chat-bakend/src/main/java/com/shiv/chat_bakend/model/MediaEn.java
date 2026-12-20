package com.shiv.chat_bakend.model;

import com.shiv.chat_bakend.enums.MediaTypeEnum;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

//This is used to keep the status of the media that is being stored
@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class MediaEn {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

//    This is the size of the files in bytes
    @Column(nullable = false)
    private Long fileSize;
//    This is the type content of the file
    @Column(nullable = false)
    private String contentType;
//    This is the original name of the file
    @Column(nullable = false)
    private String originalFileName;
//    This is the storage key provided by the server
    @Column(nullable = false,unique = true)
    private String storageKey;
//    This is the media type
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private MediaTypeEnum mediaType;

    @ManyToOne(fetch = FetchType.LAZY,optional = false)
    @JoinColumn(name = "uploaded_by",nullable = false)
    private UserEn uploadedBy;
    @CreationTimestamp
    private LocalDateTime createdAt;


}
