package com.bookworm.service;

import com.bookworm.dto.AddressDto.AddressRequest;
import com.bookworm.dto.AddressDto.AddressResponse;
import com.bookworm.entity.Address;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.AddressRepository;
import com.bookworm.repository.UserRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AddressService {

    private final AddressRepository addresses;
    private final UserRepository users;

    public AddressService(AddressRepository addresses, UserRepository users) {
        this.addresses = addresses;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> list(int userId) {
        return addresses.findByUserIdOrderByIdAsc(userId).stream().map(AddressResponse::from).toList();
    }

    @Transactional
    public AddressResponse create(int userId, AddressRequest request) {
        Address address = new Address();
        address.setUser(users.getReferenceById(userId));
        apply(address, request);
        return AddressResponse.from(addresses.save(address));
    }

    @Transactional
    public AddressResponse update(int userId, int addressId, AddressRequest request) {
        Address address = owned(userId, addressId);
        apply(address, request);
        return AddressResponse.from(address);
    }

    @Transactional
    public void delete(int userId, int addressId) {
        addresses.delete(owned(userId, addressId));
    }

    private Address owned(int userId, int addressId) {
        // Other users' addresses are reported as not found, so ids cannot be probed.
        return addresses.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> ApiException.notFound("Address not found"));
    }

    private static void apply(Address address, AddressRequest r) {
        address.setFirstName(r.firstName().trim());
        address.setLastName(r.lastName().trim());
        address.setAddressLine(r.addressLine().trim());
        address.setEmail(r.email());
        address.setPhone(r.phone());
        address.setCity(r.city().trim());
        address.setState(r.state().trim());
        address.setPin(r.pin().trim());
        if (r.country() != null && !r.country().isBlank()) {
            address.setCountry(r.country().trim());
        } else if (address.getCountry() == null) {
            address.setCountry("India");
        }
    }
}
