public class Customer{
  private int customerId;
  private int userId;
  private String address;
public Customer(int customerId, int userId, String address){
  this.customerId = customerId;
  this.userId = userId;
  this.address = address;
}
        //getter 
public int getCustomerId(){
  return customerId;
}
public int getUserId(){
  return userId;
}
public String getAddress(){
  return address;
}
        // setter
public void setCustomerId(int customerId){
  this.customerId = customerId;
}
  public void setUserId(int userId){
    this.userId = userId;
  }
  public void setAddress(String address){
    this.address = address;
  }
