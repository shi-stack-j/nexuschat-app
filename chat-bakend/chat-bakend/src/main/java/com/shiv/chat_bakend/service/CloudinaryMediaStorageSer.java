package com.shiv.chat_bakend.service;

import com.cloudinary.Cloudinary;
import org.springframework.stereotype.Component;

//This is used to handle the storage work fetching , deleting , uploading
@Component
public class CloudinaryMediaStorageSer {
    private final Cloudinary cloudinary;

    public CloudinaryMediaStorageSer(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }
}
