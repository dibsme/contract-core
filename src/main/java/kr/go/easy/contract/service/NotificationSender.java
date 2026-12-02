package kr.go.easy.contract.service;

public interface NotificationSender {
    void send(String phoneNumber, String message);
}
