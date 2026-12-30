import java.lang.classfile.instruction.NewMultiArrayInstruction;
import java.nio.file.FileAlreadyExistsException;
import java.util.*;

//enums
enum VehicleType{
    BIKE,
    CAR,
    TRUCK
}

enum SpotType{
    SMALL,
    MEDIUM,
    LARGE
}

enum TicketStatus{
    ACTIVE,
    CLOSED
}

enum AllocationType{
    FIRST_AVAILABLE,
    BEST_FIT
}

enum FeeType{
    FLAT_RATE,
    HOURLY
}

class Vehicle{
    String plateNo;
    VehicleType type;

    public Vehicle(String plateNo, VehicleType type) {
        this.plateNo = plateNo;
        this.type = type;
    }
}

class ParkingSpot{
    String spotId;
    SpotType spotType;
    Vehicle parkedVehicle;
    int floorNo;

    public ParkingSpot(String spotId, SpotType spotType, int floorNo) {
        this.spotId = spotId;
        this.spotType = spotType;
        this.floorNo = floorNo;
    }

    boolean isAvailable(){
        return parkedVehicle == null;
    }

    boolean canFit(Vehicle incomingVehicle){
        return incomingVehicle.type.ordinal() <= spotType.ordinal();
    }

    void vacate(){
        parkedVehicle = null;
    }

    void park(Vehicle vehicle){
        if (!isAvailable() || !canFit(vehicle)){
            throw new IllegalStateException("Spot unavailable or incompatible");
        }
        parkedVehicle = vehicle;
    }
}

class ParkingFloor{
    int floorNo;
    List<ParkingSpot> parkingSpots;

    public ParkingFloor(int floorNo) {
        this.floorNo = floorNo;
        parkingSpots = new ArrayList<>();
    }

    void addSpot(ParkingSpot spot){
        parkingSpots.add(spot);
    }

    int getAvailableSpotCount(){
        int count =0;
        for (ParkingSpot spot:parkingSpots){
            if (spot.isAvailable()) count+=1;
        }
        return count;
    }
}


class ParkingTicket{
     String ticketId = UUID.randomUUID().toString();
     Vehicle vehicle;
     ParkingSpot spot;
     double amount;
     long entryTime;
     long exitTime;
     TicketStatus status;

    public ParkingTicket(Vehicle vehicle, ParkingSpot spot) {
        status = TicketStatus.ACTIVE;
        this.vehicle = vehicle;
        this.spot = spot;
        entryTime = System.currentTimeMillis();
    }

    void closeTicket(double amount, long exitTime){
        if (status.equals(TicketStatus.CLOSED)){
            throw new IllegalStateException("Ticket already closed");
        }
        this.exitTime = exitTime;
        this.amount = amount;
        status = TicketStatus.CLOSED;
    }
}

// Allocation Strategies

interface SpotAllocationStrategy{
    ParkingSpot findSpot(Vehicle vehicle, List<ParkingFloor> floors);
}

class firstAvailableSAStrategy implements SpotAllocationStrategy{

    @Override
    public ParkingSpot findSpot(Vehicle vehicle, List<ParkingFloor> floors) {
        for (ParkingFloor floor: floors){
            for (ParkingSpot spot: floor.parkingSpots){
                if (spot.isAvailable() && spot.canFit(vehicle)){
                    return spot;
                }
            }
        }
        return null;
    }
}


class BestFitSAStrategy implements SpotAllocationStrategy{

    @Override
    public ParkingSpot findSpot(Vehicle vehicle, List<ParkingFloor> floors) {
        ParkingSpot bestSpot = null;
        for (ParkingFloor floor: floors){
            for (ParkingSpot spot: floor.parkingSpots){
                if (spot.isAvailable() && spot.canFit(vehicle)){
                    if (bestSpot == null || bestSpot.spotType.ordinal() > spot.spotType.ordinal())
                        bestSpot = spot;
                }
            }
        }
        return bestSpot;
    }
}


class SpotAllocationFactory {
    public static SpotAllocationStrategy getStrategy(AllocationType type){
        if(type.equals(AllocationType.FIRST_AVAILABLE))
            return new firstAvailableSAStrategy();
        else if (type.equals(AllocationType.BEST_FIT))
            return new BestFitSAStrategy();
        else return null;
    }
}

//Fee Strategy
interface FeeCalculationStrategy{
    double calculate(ParkingTicket ticket, long exitTime);
}

class FlatRateFeeCalculationStrategy implements FeeCalculationStrategy{
    @Override
    public double calculate(ParkingTicket ticket, long exitTime) {
        return 100.0;
    }
}

class HourlyFeeCalculationStrategy implements FeeCalculationStrategy{

    @Override
    public double calculate(ParkingTicket ticket, long exitTime) {
        long duration = exitTime- ticket.entryTime;
        long hour = Math.max(1, (long) Math.ceil(duration/(60*60*1000)));
        return hour * 50.0;
    }
}

class FeeCalculationFactory{
    public static FeeCalculationStrategy getStrategy(FeeType type){
        if(type.equals(FeeType.FLAT_RATE))
            return new FlatRateFeeCalculationStrategy();
        else if (type.equals(FeeType.HOURLY))
            return new HourlyFeeCalculationStrategy();
        else return null;
    }
}



//Singleton class
class ParkingLot{
    List<ParkingFloor> parkingFloors = new ArrayList<>();
    Map<String, ParkingTicket> activeTickets = new HashMap<>(); //ticketId->ticket
    Map<String, String> vehicleTicket = new HashMap<>(); //plateNo -> ticketId => to avoid duplicate parking
    SpotAllocationStrategy spotAllocationStrategy;
    FeeCalculationStrategy feeCalculationStrategy;

    private static ParkingLot instance;
    private ParkingLot(SpotAllocationStrategy allocationStrategy, FeeCalculationStrategy feeCalculationStrategy){
        this.spotAllocationStrategy = allocationStrategy;
        this.feeCalculationStrategy = feeCalculationStrategy;
    }
    public static synchronized ParkingLot getInstance(SpotAllocationStrategy strategy1, FeeCalculationStrategy strategy2 ){
        if (instance == null){
            instance = new ParkingLot(strategy1, strategy2);
        }
        return instance;
    }

    synchronized void addFloor(ParkingFloor floor){
        for (ParkingFloor floor1: parkingFloors){
            if (floor1.floorNo == floor.floorNo){
                throw new IllegalStateException("Floor already exists");
            }
        }
        parkingFloors.add(floor);
    }

    synchronized void getAvailableSpotCount(){
        for (ParkingFloor floor: parkingFloors){
            System.out.println("-Floor"+floor.floorNo+": Available Spot count: "+floor.getAvailableSpotCount());
        }
    }

    synchronized ParkingTicket parkVehicle(Vehicle vehicle){
        if (vehicleTicket.containsKey(vehicle.plateNo)){
            throw new IllegalStateException("Vehicle already parked.");
        }

        //Get compatible parking spot for this vehicle
        ParkingSpot spot = spotAllocationStrategy.findSpot(vehicle,parkingFloors);
        if (spot == null){
            throw new IllegalStateException("No suitable parking spot found");
        }
        spot.park(vehicle);

        //create Ticket
        ParkingTicket ticket = new ParkingTicket(vehicle, spot);

        //store both ticket and vehicle in map
        activeTickets.put(ticket.ticketId, ticket);
        vehicleTicket.put(vehicle.plateNo, ticket.ticketId);
        return  ticket;
    }

    synchronized double unparkVehicle(String ticketId){
        ParkingTicket ticket = activeTickets.get(ticketId);
        if (ticket == null){
            throw new IllegalArgumentException("Invalid or inactive ticket");
        }

        long exitTime = System.currentTimeMillis();
        double amount = feeCalculationStrategy.calculate(ticket,exitTime);
        //assume payment succeeds

        //close ticket, vacate spot and update map
        ticket.closeTicket(amount, exitTime);
        ticket.spot.vacate();
        activeTickets.remove(ticketId);
        vehicleTicket.remove(ticket.vehicle.plateNo);
        return amount;
    }

}


public class Main{
    public static void main(String[] args){

        ParkingLot parkingLot = ParkingLot.getInstance(
                SpotAllocationFactory.getStrategy(AllocationType.FIRST_AVAILABLE),
                FeeCalculationFactory.getStrategy(FeeType.FLAT_RATE)
        );
        ParkingFloor floor1 = new ParkingFloor(1);
        floor1.addSpot(new ParkingSpot("S1", SpotType.SMALL, 1));
        floor1.addSpot(new ParkingSpot("S2", SpotType.MEDIUM, 1));
        floor1.addSpot(new ParkingSpot("S3", SpotType.LARGE, 1));

        ParkingFloor floor2 = new ParkingFloor(2);
        floor2.addSpot(new ParkingSpot("S4", SpotType.SMALL, 2));
        floor2.addSpot(new ParkingSpot("S5", SpotType.MEDIUM, 2));
        floor2.addSpot(new ParkingSpot("S6", SpotType.LARGE, 2));

        parkingLot.addFloor(floor1);
        parkingLot.addFloor(floor2);

        Vehicle bike = new Vehicle("b123", VehicleType.BIKE);
        Vehicle car = new Vehicle("c123", VehicleType.CAR);
        Vehicle truck = new Vehicle("t123", VehicleType.TRUCK);

        parkingLot.getAvailableSpotCount();
        ParkingTicket bikeTicket = parkingLot.parkVehicle(bike);
        ParkingTicket carTicket = parkingLot.parkVehicle(car);
        ParkingTicket truckTicket = parkingLot.parkVehicle(truck);
        System.out.println("Bike parked at: " + bikeTicket.spot.spotId);
        System.out.println("Car parked at: " + carTicket.spot.spotId);
        System.out.println("Truck parked at: " + truckTicket.spot.spotId);

        parkingLot.getAvailableSpotCount();
        System.out.println("Car parking fee: " + parkingLot.unparkVehicle(carTicket.ticketId));
        parkingLot.getAvailableSpotCount();


    }
}
































